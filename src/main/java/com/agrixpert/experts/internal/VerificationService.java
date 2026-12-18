package com.agrixpert.experts.internal;

import com.agrixpert.audit.AuditEntry;
import com.agrixpert.audit.AuditLog;
import com.agrixpert.experts.DocumentType;
import com.agrixpert.experts.VerificationStatus;
import com.agrixpert.media.MediaLibrary;
import com.agrixpert.shared.web.ApiException;
import com.agrixpert.users.Role;
import com.agrixpert.users.UserAccount;
import com.agrixpert.users.UserAccounts;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin verification queue and decisions (spec 3.6). Every decision and every document view is
 * written to the audit log with the admin, time and reason.
 */
@Service
class VerificationService {

	static final Set<VerificationStatus> DEFAULT_QUEUE = Set.of(VerificationStatus.PENDING,
			VerificationStatus.UNDER_REVIEW);
	static final int QUEUE_LIMIT = 200;
	/** Matches MediaService.DOCUMENT_URL_TTL; shown to the admin as the link's expiry. */
	static final Duration DOCUMENT_LINK_TTL = Duration.ofMinutes(5);

	private final ExpertRepository experts;
	private final DocumentRepository documents;
	private final ExpertViews views;
	private final UserAccounts userAccounts;
	private final MediaLibrary media;
	private final AuditLog auditLog;
	private final JdbcClient jdbc;
	private final Clock clock;

	VerificationService(ExpertRepository experts, DocumentRepository documents, ExpertViews views,
			UserAccounts userAccounts, MediaLibrary media, AuditLog auditLog, JdbcClient jdbc, Clock clock) {
		this.experts = experts;
		this.documents = documents;
		this.views = views;
		this.userAccounts = userAccounts;
		this.media = media;
		this.auditLog = auditLog;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** Oldest submissions first, so nobody waits behind newer applications. */
	@Transactional(readOnly = true)
	List<AdminExpertSummary> queue(Collection<VerificationStatus> statuses) {
		Collection<VerificationStatus> wanted = statuses == null || statuses.isEmpty() ? DEFAULT_QUEUE : statuses;
		return jdbc.sql("""
				select e.id, e.name, e.state, e.district, e.verification_status, e.submitted_at,
				       (select count(*) from expert_documents d where d.expert_id = e.id and d.removed_at is null) as docs
				from experts e
				where e.verification_status in (:statuses)
				order by e.submitted_at nulls last, e.created_at
				limit :limit""")
			.param("statuses", wanted.stream().map(Enum::name).toList())
			.param("limit", QUEUE_LIMIT)
			.query((rs, n) -> new AdminExpertSummary(rs.getObject("id", UUID.class), rs.getString("name"),
					rs.getString("state"), rs.getString("district"),
					VerificationStatus.valueOf(rs.getString("verification_status")),
					rs.getTimestamp("submitted_at") == null ? null : rs.getTimestamp("submitted_at").toInstant(),
					rs.getInt("docs")))
			.list();
	}

	@Transactional(readOnly = true)
	AdminExpertDetail detail(UUID expertId) {
		return detail(load(expertId));
	}

	@Transactional
	DocumentLinkResponse documentLink(UUID adminId, UUID expertId, UUID documentId) {
		ExpertEntity expert = load(expertId);
		DocumentEntity doc = documents.findById(documentId)
			.filter(d -> d.getExpertId().equals(expert.getId()))
			.orElseThrow(() -> ApiException.notFound("DOCUMENT_NOT_FOUND", "Document not found"));
		URI url = media.downloadUrl(doc.getMediaId());
		auditLog.record(AuditEntry.of(adminId, Role.ADMIN.name(), "expert.document.viewed", "expert_document",
				doc.getId()).withChange(null, Map.of("expertId", expert.getId().toString(), "type", doc.getType().name())));
		return new DocumentLinkResponse(url, Instant.now(clock).plus(DOCUMENT_LINK_TTL));
	}

	@Transactional
	AdminExpertDetail review(UUID adminId, UUID expertId, ReviewRequest request) {
		ExpertEntity expert = experts.findWithLockById(expertId).orElseThrow(VerificationService::expertNotFound);
		ReviewAction action = request.action();
		VerificationStatus before = expert.getStatus();
		if (!action.from.contains(before)) {
			throw ApiException.conflict("REVIEW_NOT_ALLOWED",
					"Cannot " + action.name().toLowerCase().replace('_', ' ') + " an expert who is " + before);
		}
		String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().strip();
		if (action.reasonRequired && reason == null) {
			throw ApiException.badRequest("REASON_REQUIRED", "Give a reason for this decision");
		}

		Instant now = Instant.now(clock);
		Map<String, Object> after = new LinkedHashMap<>();
		if (action == ReviewAction.APPROVE) {
			List<DocumentEntity> checked = checkDocuments(adminId, expert, request.checkedDocumentIds(), now);
			after.put("checkedDocuments", checked.stream().map(d -> d.getType().name()).sorted().toList());
		}
		// The note is what the expert sees: what to add, or why they were rejected or suspended.
		String note = switch (action) {
			case REJECT, REQUEST_DOCUMENTS, SUSPEND -> reason;
			default -> null;
		};
		expert.changeStatus(action.to, note, now);
		after.put("status", action.to.name());
		auditLog.record(AuditEntry.of(adminId, Role.ADMIN.name(), "expert.verification." + action.name().toLowerCase(),
				"expert", expert.getId()).withChange(Map.of("status", before.name()), after).withReason(reason));
		return detail(expert);
	}

	/** Marks the documents the admin verified. A government ID must be among them. */
	private List<DocumentEntity> checkDocuments(UUID adminId, ExpertEntity expert, List<UUID> ids, Instant now) {
		Set<UUID> wanted = new HashSet<>(ids == null ? List.of() : ids);
		List<DocumentEntity> active = documents.findByExpertIdAndRemovedAtIsNullOrderByCreatedAt(expert.getId());
		List<DocumentEntity> checked = active.stream().filter(d -> wanted.contains(d.getId())).toList();
		if (checked.size() != wanted.size()) {
			throw ApiException.badRequest("DOCUMENT_NOT_FOUND", "A checked document does not belong to this expert");
		}
		if (checked.stream().noneMatch(d -> d.getType() == DocumentType.GOVERNMENT_ID)) {
			throw ApiException.badRequest("ID_CHECK_REQUIRED", "Check the expert's government ID before approving");
		}
		checked.forEach(d -> d.markChecked(adminId, now));
		return checked;
	}

	private AdminExpertDetail detail(ExpertEntity expert) {
		String mobile = userAccounts.findById(expert.getUserId()).map(UserAccount::mobile).orElse("");
		List<ReviewAction> allowed = Arrays.stream(ReviewAction.values())
			.filter(a -> a.from.contains(expert.getStatus()))
			.toList();
		return new AdminExpertDetail(views.profile(expert), mobile, expert.getStatus(), expert.getStatusNote(),
				expert.getSubmittedAt(), expert.getVerifiedAt(),
				documents.findByExpertIdAndRemovedAtIsNullOrderByCreatedAt(expert.getId())
					.stream()
					.map(views::adminDocument)
					.toList(),
				allowed);
	}

	private ExpertEntity load(UUID expertId) {
		return experts.findById(expertId).orElseThrow(VerificationService::expertNotFound);
	}

	private static ApiException expertNotFound() {
		return ApiException.notFound("EXPERT_NOT_FOUND", "Expert not found");
	}
}
