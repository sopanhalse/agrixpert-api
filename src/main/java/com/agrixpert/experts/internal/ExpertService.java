package com.agrixpert.experts.internal;

import com.agrixpert.audit.AuditEntry;
import com.agrixpert.audit.AuditLog;
import com.agrixpert.crops.CropDirectory;
import com.agrixpert.experts.ExpertDirectory;
import com.agrixpert.experts.VerificationStatus;
import com.agrixpert.media.MediaLibrary;
import com.agrixpert.media.MediaPurpose;
import com.agrixpert.shared.web.ApiException;
import com.agrixpert.users.Role;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The expert's own profile and documents, and the list of verified experts farmers can browse.
 * Experts can edit only in DRAFT or NEEDS_MORE_DOCUMENTS, so what an admin verified does not
 * change underneath them.
 */
@Service
class ExpertService implements ExpertDirectory {

	private final ExpertRepository experts;
	private final DocumentRepository documents;
	private final SpecializationCatalog specializations;
	private final CropDirectory crops;
	private final MediaLibrary media;
	private final ExpertViews views;
	private final AuditLog auditLog;
	private final ExpertSearch search;
	private final WorkingHours workingHours;
	private final Clock clock;

	ExpertService(ExpertRepository experts, DocumentRepository documents, SpecializationCatalog specializations,
			CropDirectory crops, MediaLibrary media, ExpertViews views, AuditLog auditLog, ExpertSearch search,
			WorkingHours workingHours, Clock clock) {
		this.experts = experts;
		this.documents = documents;
		this.specializations = specializations;
		this.crops = crops;
		this.media = media;
		this.views = views;
		this.auditLog = auditLog;
		this.search = search;
		this.workingHours = workingHours;
		this.clock = clock;
	}

	// ---- Expert's own account -----------------------------------------------------------

	@Transactional(readOnly = true)
	MyExpertResponse me(UUID userId) {
		ExpertEntity expert = experts.findByUserId(userId).orElse(null);
		if (expert == null) {
			return new MyExpertResponse(VerificationStatus.DRAFT, null, null, List.of(),
					views.missingForSubmission(null, List.of()), true, null);
		}
		List<DocumentEntity> docs = activeDocuments(expert);
		return new MyExpertResponse(expert.getStatus(), expert.getStatusNote(), views.profile(expert),
				docs.stream().map(views::document).toList(), views.missingForSubmission(expert, docs),
				expert.getStatus().editableByExpert(), views.availability(expert));
	}

	/** Saving the profile for the first time registers the user as an expert. */
	@Transactional
	MyExpertResponse saveProfile(UUID userId, ExpertProfileRequest request) {
		Optional<ExpertEntity> existing = experts.findWithLockByUserId(userId);
		ExpertEntity expert = existing.orElseGet(() -> new ExpertEntity(userId));
		requireEditable(expert);
		if (specializations.findAll(request.specializationIds()).size() != request.specializationIds().size()) {
			throw ApiException.badRequest("SPECIALIZATION_NOT_FOUND", "Unknown specialization");
		}
		Set<UUID> cropIds = new HashSet<>(request.cropIds() == null ? List.of() : request.cropIds());
		if (crops.findAll(cropIds).size() != cropIds.size()) {
			throw ApiException.badRequest("CROP_NOT_FOUND", "Unknown crop");
		}
		expert.applyProfile(request);
		if (request.photoUploadId() != null) {
			expert.setPhotoMediaId(media.attach(request.photoUploadId(), userId, MediaPurpose.EXPERT_PHOTO).id());
		}
		experts.saveAndFlush(expert);
		if (existing.isEmpty()) {
			auditLog.record(AuditEntry.of(userId, Role.EXPERT.name(), "expert.registered", "expert", expert.getId()));
		}
		return me(userId);
	}

	@Transactional
	MyExpertResponse addDocument(UUID userId, AddDocumentRequest request) {
		ExpertEntity expert = experts.findWithLockByUserId(userId)
			.orElseThrow(() -> ApiException.conflict("PROFILE_REQUIRED", "Save your profile before adding documents"));
		requireEditable(expert);
		UUID mediaId = media.attach(request.uploadId(), userId, MediaPurpose.EXPERT_DOCUMENT).id();
		DocumentEntity doc = documents.saveAndFlush(new DocumentEntity(expert.getId(), request.type(), mediaId));
		auditLog.record(AuditEntry.of(userId, Role.EXPERT.name(), "expert.document.added", "expert_document", doc.getId())
			.withChange(Map.of(), Map.of("type", request.type().name())));
		return me(userId);
	}

	@Transactional
	MyExpertResponse removeDocument(UUID userId, UUID documentId) {
		ExpertEntity expert = experts.findWithLockByUserId(userId).orElseThrow(ExpertService::documentNotFound);
		requireEditable(expert);
		DocumentEntity doc = documents.findById(documentId)
			.filter(d -> d.getExpertId().equals(expert.getId()) && !d.isRemoved())
			.orElseThrow(ExpertService::documentNotFound);
		doc.remove(Instant.now(clock));
		auditLog.record(AuditEntry.of(userId, Role.EXPERT.name(), "expert.document.removed", "expert_document",
				doc.getId()));
		return me(userId);
	}

	@Transactional
	MyExpertResponse submit(UUID userId) {
		ExpertEntity expert = experts.findWithLockByUserId(userId).orElse(null);
		List<DocumentEntity> docs = expert == null ? List.of() : activeDocuments(expert);
		List<String> missing = views.missingForSubmission(expert, docs);
		if (!missing.isEmpty()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "SUBMISSION_INCOMPLETE",
					"Complete your profile and add the required documents", Map.of("missing", missing));
		}
		requireEditable(expert);
		VerificationStatus before = expert.getStatus();
		expert.submit(Instant.now(clock));
		auditLog.record(AuditEntry.of(userId, Role.EXPERT.name(), "expert.verification.submitted", "expert",
				expert.getId()).withChange(Map.of("status", before.name()), Map.of("status", expert.getStatus().name())));
		return me(userId);
	}

	/** Only verified experts: nobody else can receive requests (spec 3.7). */
	@Transactional
	MyExpertResponse setAvailability(UUID userId, AvailabilityRequest request) {
		ExpertEntity expert = experts.findWithLockByUserId(userId)
			.filter(e -> e.getStatus() == VerificationStatus.VERIFIED)
			.orElseThrow(() -> ApiException.conflict("EXPERT_NOT_VERIFIED", "You can set this once you are verified"));
		List<WorkingDay> days = request.workingHours();
		if (days.stream().map(WorkingDay::weekday).distinct().count() != days.size()
				|| days.stream().anyMatch(d -> !d.from().isBefore(d.to()))) {
			throw ApiException.badRequest("WORKING_HOURS_INVALID",
					"Give one period per day, with the start before the end");
		}
		expert.setAvailability(request.status());
		workingHours.replace(expert.getId(), days);
		return me(userId);
	}

	// ---- Directory of verified experts --------------------------------------------------

	@Transactional(readOnly = true)
	List<PublicExpertResponse> search(UUID callerId, ExpertSearch.Filters filters, ExpertSearch.Match match, int offset,
			int limit) {
		List<UUID> ranked = search.find(callerId, filters, match, offset, limit);
		return experts.findAllById(ranked)
			.stream()
			.sorted(java.util.Comparator.comparingInt(e -> ranked.indexOf(e.getId())))
			.map(e -> views.publicProfile(e, activeDocuments(e)))
			.toList();
	}

	RankingResponse ranking() {
		return search.ranking();
	}

	/** Only verified experts can be seen; anything else is reported as not found. */
	@Transactional(readOnly = true)
	PublicExpertResponse publicProfile(UUID expertId) {
		ExpertEntity expert = experts.findById(expertId)
			.filter(e -> e.getStatus() == VerificationStatus.VERIFIED)
			.orElseThrow(() -> ApiException.notFound("EXPERT_NOT_FOUND", "Expert not found"));
		return views.publicProfile(expert, activeDocuments(expert));
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isVerified(UUID expertId) {
		return experts.findById(expertId).map(e -> e.getStatus() == VerificationStatus.VERIFIED).orElse(false);
	}

	List<SpecializationResponse> specializations() {
		return specializations.active();
	}

	private List<DocumentEntity> activeDocuments(ExpertEntity expert) {
		return documents.findByExpertIdAndRemovedAtIsNullOrderByCreatedAt(expert.getId());
	}

	private static void requireEditable(ExpertEntity expert) {
		if (!expert.getStatus().editableByExpert()) {
			throw ApiException.conflict("PROFILE_LOCKED", "Your profile cannot be changed while it is "
					+ expert.getStatus().name().toLowerCase().replace('_', ' '));
		}
	}

	private static ApiException documentNotFound() {
		return ApiException.notFound("DOCUMENT_NOT_FOUND", "Document not found");
	}
}
