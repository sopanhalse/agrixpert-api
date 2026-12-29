package com.agrixpert.experts.internal;

import com.agrixpert.crops.CropDirectory;
import com.agrixpert.experts.Availability;
import com.agrixpert.experts.DocumentType;
import com.agrixpert.media.MediaLibrary;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Builds response objects from entities, resolving specialization and crop names and photo links. */
@Component
class ExpertViews {

	private final SpecializationCatalog specializations;
	private final CropDirectory crops;
	private final MediaLibrary media;
	private final WorkingHours workingHours;
	private final Clock clock;

	ExpertViews(SpecializationCatalog specializations, CropDirectory crops, MediaLibrary media,
			WorkingHours workingHours, Clock clock) {
		this.specializations = specializations;
		this.crops = crops;
		this.media = media;
		this.workingHours = workingHours;
		this.clock = clock;
	}

	ExpertProfileResponse profile(ExpertEntity e) {
		return new ExpertProfileResponse(e.getId(), e.getName(), e.getEmail(), photoUrl(e), e.getYearsExperience(),
				e.getBio(), e.getOrganization(), e.getState(), e.getDistrict(), List.copyOf(e.getLanguages()),
				specializations.findAll(e.getSpecializationIds()), crops(e), qualifications(e));
	}

	PublicExpertResponse publicProfile(ExpertEntity e, List<DocumentEntity> documents) {
		List<DocumentType> checked = documents.stream()
			.filter(d -> d.getStatus() == DocumentStatus.CHECKED)
			.map(DocumentEntity::getType)
			.distinct()
			.sorted()
			.toList();
		List<WorkingDay> hours = workingHours.of(e.getId());
		Instant now = Instant.now(clock);
		Availability availability = WorkingHours.effective(e.getAvailability(), hours, now);
		return new PublicExpertResponse(e.getId(), e.getName(), photoUrl(e), e.getYearsExperience(), e.getBio(),
				e.getOrganization(), e.getState(), e.getDistrict(), List.copyOf(e.getLanguages()),
				specializations.findAll(e.getSpecializationIds()), crops(e), qualifications(e), checked,
				e.getVerifiedAt(), e.getAverageRating(), e.getConsultationCount(), e.getReviewCount(),
				e.getMedianResponseMinutes(), availability,
				availability == Availability.OFFLINE ? WorkingHours.nextStart(hours, now) : null, hours);
	}

	AvailabilityResponse availability(ExpertEntity e) {
		return new AvailabilityResponse(e.getAvailability(), workingHours.of(e.getId()));
	}

	DocumentResponse document(DocumentEntity d) {
		return new DocumentResponse(d.getId(), d.getType(), d.getStatus(), d.getCreatedAt());
	}

	AdminDocumentResponse adminDocument(DocumentEntity d) {
		return new AdminDocumentResponse(d.getId(), d.getType(), d.getStatus(), d.getCreatedAt(), d.getReviewedAt());
	}

	/** What is still needed before the expert can submit: PROFILE and any missing required document. */
	List<String> missingForSubmission(ExpertEntity expert, List<DocumentEntity> documents) {
		List<String> missing = new ArrayList<>();
		if (expert == null) {
			missing.add("PROFILE");
		}
		Set<DocumentType> present = documents.stream().map(DocumentEntity::getType).collect(
				java.util.stream.Collectors.toSet());
		for (DocumentType type : DocumentType.values()) {
			if (type.requiredForSubmission() && !present.contains(type)) {
				missing.add(type.name());
			}
		}
		return missing;
	}

	private URI photoUrl(ExpertEntity e) {
		return e.getPhotoMediaId() == null ? null : media.downloadUrl(e.getPhotoMediaId());
	}

	private List<CropRef> crops(ExpertEntity e) {
		return crops.findAll(e.getCropIds()).stream().map(c -> new CropRef(c.id(), c.code(), c.names())).toList();
	}

	private static List<QualificationDto> qualifications(ExpertEntity e) {
		return e.getQualifications()
			.stream()
			.map(q -> new QualificationDto(q.degree(), q.institution(), q.yearCompleted()))
			.toList();
	}
}
