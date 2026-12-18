package com.agrixpert.audit;

import java.util.Map;
import java.util.UUID;

/**
 * One audited action. {@code before}/{@code after} hold only the fields that matter, never secrets
 * (OTP codes, tokens) or document contents.
 *
 * @param actorId null for system actions (scheduled jobs)
 * @param action dotted verb, e.g. "user.role.assigned", "expert.verification.approved"
 */
public record AuditEntry(UUID actorId, String actorRole, String action, String entityType, String entityId,
		Map<String, Object> before, Map<String, Object> after, String reason) {

	public static AuditEntry of(UUID actorId, String actorRole, String action, String entityType, Object entityId) {
		return new AuditEntry(actorId, actorRole, action, entityType, entityId == null ? null : entityId.toString(),
				null, null, null);
	}

	public AuditEntry withChange(Map<String, Object> before, Map<String, Object> after) {
		return new AuditEntry(actorId, actorRole, action, entityType, entityId, before, after, reason);
	}

	public AuditEntry withReason(String reason) {
		return new AuditEntry(actorId, actorRole, action, entityType, entityId, before, after, reason);
	}
}
