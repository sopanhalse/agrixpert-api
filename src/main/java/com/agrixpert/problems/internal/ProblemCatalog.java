package com.agrixpert.problems.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Problem categories with their questions (read-only until the admin master-data screens). */
@Component
class ProblemCatalog {

	private static final TypeReference<Map<String, String>> NAMES = new TypeReference<>() {
	};
	private static final TypeReference<List<ProblemOptionResponse>> OPTIONS = new TypeReference<>() {
	};

	private final JdbcClient jdbc;
	private final JsonMapper json;

	ProblemCatalog(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	List<ProblemCategoryResponse> active() {
		return all().values().stream().filter(Entry::active).map(Entry::category).toList();
	}

	/** Every category by id, retired ones included, so old reports keep their labels. */
	Map<UUID, Entry> all() {
		Map<UUID, Entry> categories = new LinkedHashMap<>();
		jdbc.sql("select id, code, names::text as names, active from problem_categories order by sort_order, code")
			.query((rs, n) -> new Entry(
					new ProblemCategoryResponse(rs.getObject("id", UUID.class), rs.getString("code"),
							json.readValue(rs.getString("names"), NAMES), new ArrayList<>()),
					rs.getBoolean("active")))
			.list()
			.forEach(e -> categories.put(e.category().id(), e));
		jdbc.sql("""
				select l.category_id, q.code, q.names::text as names, q.options::text as options
				from problem_category_questions l join problem_questions q on q.id = l.question_id
				order by l.category_id, l.sort_order""").query(rs -> {
			categories.get(rs.getObject("category_id", UUID.class))
				.category()
				.questions()
				.add(new ProblemQuestionResponse(rs.getString("code"), json.readValue(rs.getString("names"), NAMES),
						json.readValue(rs.getString("options"), OPTIONS)));
		});
		return categories;
	}

	/** Every question by code, including ones no longer linked to a category. */
	Map<String, ProblemQuestionResponse> questions() {
		Map<String, ProblemQuestionResponse> questions = new LinkedHashMap<>();
		jdbc.sql("select code, names::text as names, options::text as options from problem_questions")
			.query((rs, n) -> new ProblemQuestionResponse(rs.getString("code"),
					json.readValue(rs.getString("names"), NAMES), json.readValue(rs.getString("options"), OPTIONS)))
			.list()
			.forEach(q -> questions.put(q.code(), q));
		return questions;
	}

	record Entry(ProblemCategoryResponse category, boolean active) {
	}
}
