package com.agrixpert.audit.internal;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

record AuditLogEntryResponse(@Schema(requiredMode = REQUIRED) UUID id, UUID actorId, String actorRole,
		@Schema(requiredMode = REQUIRED) String action, @Schema(requiredMode = REQUIRED) String entityType,
		String entityId, Map<String, Object> before, Map<String, Object> after, String reason, String ip,
		@Schema(requiredMode = REQUIRED) Instant occurredAt) {
}

/** Pass {@code nextCursor} as {@code cursor} to get the next (older) page; null means no more. */
record AuditLogPage(@Schema(requiredMode = REQUIRED) List<AuditLogEntryResponse> items, String nextCursor) {
}

/** Read-only audit log viewer for admins (spec 3.15). Newest first, cursor-paginated. */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@Tag(name = "Admin: audit log")
@PreAuthorize("hasRole('ADMIN')")
class AuditLogController {

	static final int MAX_PAGE = 100;
	private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
	};

	private final JdbcClient jdbc;
	private final JsonMapper json;

	AuditLogController(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@GetMapping
	@Transactional(readOnly = true)
	@Operation(summary = "Filter by entity (e.g. expert + id), actor or action prefix (e.g. expert.verification)")
	AuditLogPage list(@RequestParam(required = false) String entityType, @RequestParam(required = false) String entityId,
			@RequestParam(required = false) UUID actorId, @RequestParam(required = false) String action,
			@RequestParam(required = false) String cursor, @RequestParam(defaultValue = "50") int limit) {
		int size = Math.clamp(limit, 1, MAX_PAGE);
		StringBuilder sql = new StringBuilder("""
				select id, actor_id, actor_role, action, entity_type, entity_id, before::text as before,
				       after::text as after, reason, ip, occurred_at
				from audit_logs where true""");
		Map<String, Object> params = new HashMap<>();
		if (entityType != null && !entityType.isBlank()) {
			sql.append(" and entity_type = :entityType");
			params.put("entityType", entityType);
		}
		if (entityId != null && !entityId.isBlank()) {
			sql.append(" and entity_id = :entityId");
			params.put("entityId", entityId);
		}
		if (actorId != null) {
			sql.append(" and actor_id = :actorId");
			params.put("actorId", actorId);
		}
		if (action != null && !action.isBlank()) {
			sql.append(" and action like :action");
			params.put("action", action.replace("%", "").replace("_", "\\_") + "%");
		}
		Cursor after = Cursor.parse(cursor);
		if (after != null) {
			sql.append(" and (occurred_at, id) < (:cursorAt, :cursorId)");
			params.put("cursorAt", Timestamp.from(after.at()));
			params.put("cursorId", after.id());
		}
		sql.append(" order by occurred_at desc, id desc limit ").append(size + 1);

		List<AuditLogEntryResponse> rows = jdbc.sql(sql.toString())
			.params(params)
			.query((rs, n) -> new AuditLogEntryResponse(rs.getObject("id", UUID.class),
					rs.getObject("actor_id", UUID.class), rs.getString("actor_role"), rs.getString("action"),
					rs.getString("entity_type"), rs.getString("entity_id"), readMap(rs.getString("before")),
					readMap(rs.getString("after")), rs.getString("reason"), rs.getString("ip"),
					rs.getTimestamp("occurred_at").toInstant()))
			.list();
		if (rows.size() <= size) {
			return new AuditLogPage(rows, null);
		}
		List<AuditLogEntryResponse> page = rows.subList(0, size);
		AuditLogEntryResponse last = page.getLast();
		return new AuditLogPage(page, last.occurredAt() + "|" + last.id());
	}

	private Map<String, Object> readMap(String value) {
		return value == null ? null : json.readValue(value, MAP);
	}

	record Cursor(Instant at, UUID id) {

		static Cursor parse(String value) {
			if (value == null || value.isBlank()) {
				return null;
			}
			String[] parts = value.split("\\|", 2);
			try {
				return new Cursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
			}
			catch (RuntimeException e) {
				throw com.agrixpert.shared.web.ApiException.badRequest("CURSOR_INVALID", "Invalid cursor");
			}
		}
	}
}
