package com.agrixpert.audit.internal;

import com.agrixpert.audit.AuditEntry;
import com.agrixpert.audit.AuditLog;
import com.agrixpert.shared.web.ClientIp;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
class JdbcAuditLog implements AuditLog {

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final Clock clock;

	JdbcAuditLog(JdbcClient jdbc, JsonMapper json, Clock clock) {
		this.jdbc = jdbc;
		this.json = json;
		this.clock = clock;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(AuditEntry e) {
		Timestamp now = Timestamp.from(Instant.now(clock));
		jdbc.sql("""
				insert into audit_logs (id, actor_id, actor_role, action, entity_type, entity_id, before, after,
				                        reason, ip, occurred_at, created_at, updated_at)
				values (:id, :actorId, :actorRole, :action, :entityType, :entityId, cast(:before as jsonb),
				        cast(:after as jsonb), :reason, :ip, :now, :now, :now)
				""")
			.param("id", UUID.randomUUID())
			.param("actorId", e.actorId())
			.param("actorRole", e.actorRole())
			.param("action", e.action())
			.param("entityType", e.entityType())
			.param("entityId", e.entityId())
			.param("before", toJson(e.before()))
			.param("after", toJson(e.after()))
			.param("reason", e.reason())
			.param("ip", ClientIp.current())
			.param("now", now)
			.update();
	}

	private String toJson(Map<String, Object> value) {
		return value == null ? null : json.writeValueAsString(value);
	}
}
