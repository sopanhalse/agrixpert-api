package com.agrixpert.problems.internal;

import com.agrixpert.experts.SpecializationDirectory;
import com.agrixpert.experts.SpecializationDirectory.SpecializationSummary;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Suggests which kind of expert fits a problem (spec 3.5). Fixed rules from
 * category_specialization_map, no model calls. Everything else calls {@link #suggest}, so another
 * method can replace the rules later.
 */
@Component
class ExpertTypeSuggester {

	private final JdbcClient jdbc;
	private final SpecializationDirectory specializations;

	ExpertTypeSuggester(JdbcClient jdbc, SpecializationDirectory specializations) {
		this.jdbc = jdbc;
		this.specializations = specializations;
	}

	/** Best match first, never empty. Rules for the crop replace the general rules of the category. */
	List<SpecializationSummary> suggest(UUID categoryId, UUID cropId) {
		List<UUID> ids = jdbc.sql("""
				select m.specialization_id
				from category_specialization_map m join specializations s on s.id = m.specialization_id
				where s.active and m.category_id = :category
				  and m.crop_id is not distinct from (
				      select r.crop_id from category_specialization_map r
				      join specializations rs on rs.id = r.specialization_id
				      where rs.active and r.category_id = :category and r.crop_id = :crop limit 1)
				order by m.priority, s.sort_order""")
			.param("category", categoryId)
			.param("crop", cropId)
			.query(UUID.class)
			.list();
		if (ids.isEmpty()) {
			return List.of(specializations.general());
		}
		List<SpecializationSummary> found = specializations.summaries(ids);
		return ids.stream().flatMap(id -> found.stream().filter(s -> s.id().equals(id))).toList();
	}
}
