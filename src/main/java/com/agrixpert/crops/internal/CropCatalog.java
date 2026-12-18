package com.agrixpert.crops.internal;

import com.agrixpert.crops.CropDirectory;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Crop master data (read-only until the admin master-data screens in M3). Names are per language,
 * e.g. {"en": "Cotton", "hi": "कपास"}.
 */
@Component
class CropCatalog implements CropDirectory {

	private static final TypeReference<Map<String, String>> NAMES = new TypeReference<>() {
	};

	private final JdbcClient jdbc;
	private final JsonMapper json;

	CropCatalog(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	List<CropResponse> active() {
		return jdbc.sql("select id, code, names::text as names, category from crops where active order by sort_order, code")
			.query((rs, n) -> map(rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("names"),
					rs.getString("category")))
			.list();
	}

	Optional<CropResponse> find(UUID id) {
		return jdbc.sql("select id, code, names::text as names, category from crops where id = :id")
			.param("id", id)
			.query((rs, n) -> map(rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("names"),
					rs.getString("category")))
			.optional();
	}

	@Override
	public List<CropSummary> findAll(Collection<UUID> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("select id, code, names::text as names from crops where id in (:ids) order by sort_order, code")
			.param("ids", ids)
			.query((rs, n) -> new CropSummary(rs.getObject("id", UUID.class), rs.getString("code"),
					json.readValue(rs.getString("names"), NAMES)))
			.list();
	}

	private CropResponse map(UUID id, String code, String names, String category) {
		return new CropResponse(id, code, json.readValue(names, NAMES), category);
	}
}
