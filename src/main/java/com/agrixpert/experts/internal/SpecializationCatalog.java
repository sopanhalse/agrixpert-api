package com.agrixpert.experts.internal;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Specialization master data (read-only until the admin master-data screens in M3). */
@Component
class SpecializationCatalog {

	private static final TypeReference<Map<String, String>> NAMES = new TypeReference<>() {
	};

	private final JdbcClient jdbc;
	private final JsonMapper json;

	SpecializationCatalog(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	List<SpecializationResponse> active() {
		return jdbc.sql("select id, code, names::text as names from specializations where active order by sort_order")
			.query((rs, n) -> new SpecializationResponse(rs.getObject("id", UUID.class), rs.getString("code"),
					json.readValue(rs.getString("names"), NAMES)))
			.list();
	}

	List<SpecializationResponse> findAll(Collection<UUID> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("select id, code, names::text as names from specializations where id in (:ids) order by sort_order")
			.param("ids", ids)
			.query((rs, n) -> new SpecializationResponse(rs.getObject("id", UUID.class), rs.getString("code"),
					json.readValue(rs.getString("names"), NAMES)))
			.list();
	}
}
