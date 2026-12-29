package com.agrixpert.problems.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Reads and writes problems and problem_media. */
@Repository
class ProblemStore {

	private static final TypeReference<Map<String, String>> ANSWERS = new TypeReference<>() {
	};
	private static final String SELECT = """
			select id, reported_by, farm_id, cycle_id, crop_id, category_id, description, answers::text as answers,
			       suggested_specialization_id, created_at
			from problems\s""";

	private final JdbcClient jdbc;
	private final JsonMapper json;

	ProblemStore(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/** False if the id exists already. A concurrent retry waits here until the first request is done. */
	boolean insert(Problem p) {
		return jdbc.sql("""
				insert into problems (id, reported_by, farm_id, cycle_id, crop_id, category_id, description, answers,
				                      suggested_specialization_id, created_at, updated_at)
				values (:id, :reportedBy, :farmId, :cycleId, :cropId, :categoryId, :description, cast(:answers as jsonb),
				        :suggested, :now, :now)
				on conflict (id) do nothing""")
			.param("id", p.id())
			.param("reportedBy", p.reportedBy())
			.param("farmId", p.farmId())
			.param("cycleId", p.cycleId())
			.param("cropId", p.cropId())
			.param("categoryId", p.categoryId())
			.param("description", p.description())
			.param("answers", json.writeValueAsString(p.answers()))
			.param("suggested", p.suggestedSpecializationId())
			.param("now", Timestamp.from(p.createdAt()))
			.update() == 1;
	}

	void addPhoto(UUID problemId, UUID mediaId, int position, Instant now) {
		jdbc.sql("""
				insert into problem_media (id, problem_id, media_id, type, sort_order, created_at, updated_at)
				values (:id, :problemId, :mediaId, 'PHOTO', :position, :now, :now)""")
			.param("id", UUID.randomUUID())
			.param("problemId", problemId)
			.param("mediaId", mediaId)
			.param("position", position)
			.param("now", Timestamp.from(now))
			.update();
	}

	Optional<Problem> find(UUID id) {
		return jdbc.sql(SELECT + "where id = :id").param("id", id).query(this::map).optional();
	}

	/** Newest first. {@code cycleId} may be null for all of the farmer's problems. */
	List<Problem> findByReporter(UUID userId, UUID cycleId) {
		return jdbc.sql(SELECT + """
				where reported_by = :user and (cast(:cycle as uuid) is null or cycle_id = :cycle)
				order by created_at desc""")
			.param("user", userId)
			.param("cycle", cycleId, java.sql.Types.OTHER)
			.query(this::map)
			.list();
	}

	List<UUID> photos(UUID problemId) {
		return jdbc.sql("select media_id from problem_media where problem_id = :id order by sort_order")
			.param("id", problemId)
			.query(UUID.class)
			.list();
	}

	private Problem map(ResultSet rs, int row) throws SQLException {
		return new Problem(rs.getObject("id", UUID.class), rs.getObject("reported_by", UUID.class),
				rs.getObject("farm_id", UUID.class), rs.getObject("cycle_id", UUID.class),
				rs.getObject("crop_id", UUID.class), rs.getObject("category_id", UUID.class),
				rs.getString("description"), json.readValue(rs.getString("answers"), ANSWERS),
				rs.getObject("suggested_specialization_id", UUID.class), rs.getTimestamp("created_at").toInstant());
	}

	record Problem(UUID id, UUID reportedBy, UUID farmId, UUID cycleId, UUID cropId, UUID categoryId, String description,
			Map<String, String> answers, UUID suggestedSpecializationId, Instant createdAt) {
	}
}
