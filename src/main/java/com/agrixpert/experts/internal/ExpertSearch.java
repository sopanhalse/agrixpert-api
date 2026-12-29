package com.agrixpert.experts.internal;

import com.agrixpert.settings.AppSettings;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** What ranking looks at, in the order of spec 3.8. Weights are in the setting expert_ranking. */
enum RankingFactor {
	CROP, SPECIALIZATION, LANGUAGE, AVAILABILITY, RATING, RESPONSE_TIME, EXPERIENCE
}

record RankingSettings(Map<RankingFactor, Integer> weights, int minReviews, int fullExperienceYears) {

	int weight(RankingFactor factor) {
		return weights.getOrDefault(factor, 0);
	}
}

/**
 * Finds and ranks verified experts (spec 3.8). Each factor scores 0 to 1 and is multiplied by its
 * weight. Nothing else counts: there is no paid promotion, and none may be added here.
 */
@Component
class ExpertSearch {

	private static final String HAS_SPECIALIZATION = "exists (select 1 from expert_specializations s"
			+ " where s.expert_id = e.id and s.specialization_id = :%s)";
	private static final String HAS_CROP = "exists (select 1 from expert_crops c"
			+ " where c.expert_id = e.id and c.crop_id = :%s)";
	private static final String SPEAKS = "e.languages @> array[cast(:%s as varchar)]";
	/** Same rule as {@link WorkingHours#effective}. */
	private static final String WORKING = "(not exists (select 1 from expert_working_hours h where h.expert_id = e.id)"
			+ " or exists (select 1 from expert_working_hours h where h.expert_id = e.id and h.weekday = :weekday"
			+ " and cast(:time as time) >= h.start_time and cast(:time as time) < h.end_time))";
	private static final String AVAILABLE = "(e.availability_status = 'AVAILABLE' and " + WORKING + ")";

	private final JdbcClient jdbc;
	private final AppSettings settings;
	private final Clock clock;

	ExpertSearch(JdbcClient jdbc, AppSettings settings, Clock clock) {
		this.jdbc = jdbc;
		this.settings = settings;
		this.clock = clock;
	}

	RankingResponse ranking() {
		RankingSettings ranking = settings();
		List<RankingFactorResponse> factors = java.util.Arrays.stream(RankingFactor.values())
			.map(f -> new RankingFactorResponse(f, ranking.weight(f)))
			.sorted(Comparator.comparingInt(RankingFactorResponse::weight).reversed())
			.toList();
		return new RankingResponse(factors, ranking.minReviews());
	}

	/** Ids of matching experts, best first. Leaves out the caller: nobody can consult themselves (spec section 2). */
	List<UUID> find(UUID callerId, Filters f, Match match, int offset, int limit) {
		RankingSettings ranking = settings();
		Map<String, Object> params = new HashMap<>();
		List<String> where = new ArrayList<>(List.of("e.verification_status = 'VERIFIED'", "e.user_id <> :caller"));
		params.put("caller", callerId);
		ZonedDateTime now = Instant.now(clock).atZone(WorkingHours.INDIA);
		params.put("weekday", now.getDayOfWeek().getValue());
		params.put("time", now.toLocalTime().truncatedTo(ChronoUnit.SECONDS).toString());

		add(where, params, HAS_SPECIALIZATION, "specialization", f.specializationId());
		add(where, params, HAS_CROP, "crop", f.cropId());
		add(where, params, SPEAKS, "language", f.language());
		add(where, params, "lower(e.state) = lower(:%s)", "state", strip(f.state()));
		add(where, params, "lower(e.district) = lower(:%s)", "district", strip(f.district()));
		add(where, params, "e.average_rating >= :%s", "minRating", f.minRating());
		add(where, params, "e.years_experience >= :%s", "minExperience", f.minExperience());
		if (f.availableNow()) {
			where.add(AVAILABLE);
		}

		// Factors the farmer gave nothing for (no crop, for example) are equal for everyone, so left out.
		List<String> score = new ArrayList<>();
		addMatch(score, params, ranking, RankingFactor.CROP, HAS_CROP, "matchCrop", match.cropId());
		addMatch(score, params, ranking, RankingFactor.SPECIALIZATION, HAS_SPECIALIZATION, "matchSpecialization",
				match.specializationId());
		addMatch(score, params, ranking, RankingFactor.LANGUAGE, SPEAKS, "matchLanguage", match.language());
		score.add(ranking.weight(RankingFactor.AVAILABILITY) + " * case when " + AVAILABLE + " then 1.0"
				+ " when e.availability_status = 'BUSY' and " + WORKING + " then 0.5 else 0 end");
		// Too few reviews, or no answers yet, count as average so that new experts are not pushed down.
		score.add(ranking.weight(RankingFactor.RATING) + " * case when e.review_count >= " + ranking.minReviews()
				+ " and e.average_rating is not null then e.average_rating / 5.0 else 0.5 end");
		score.add(ranking.weight(RankingFactor.RESPONSE_TIME)
				+ " * coalesce(greatest(0, 1 - e.median_response_minutes / 1440.0), 0.5)");
		score.add(ranking.weight(RankingFactor.EXPERIENCE) + " * least(1, e.years_experience / "
				+ Math.max(1, ranking.fullExperienceYears()) + ".0)");

		params.put("limit", limit);
		params.put("offset", offset);
		return jdbc.sql("select e.id from experts e where " + String.join(" and ", where) + " order by "
				+ String.join(" + ", score) + " desc, e.name, e.id limit :limit offset :offset")
			.params(params)
			.query(UUID.class)
			.list();
	}

	private RankingSettings settings() {
		return settings.get("expert_ranking", RankingSettings.class);
	}

	private static void add(List<String> where, Map<String, Object> params, String condition, String name, Object value) {
		if (value != null) {
			where.add(condition.formatted(name));
			params.put(name, value);
		}
	}

	private static void addMatch(List<String> score, Map<String, Object> params, RankingSettings ranking,
			RankingFactor factor, String condition, String name, Object value) {
		if (value != null) {
			score.add(ranking.weight(factor) + " * case when " + condition.formatted(name) + " then 1.0 else 0 end");
			params.put(name, value);
		}
	}

	private static String strip(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

	/** Only experts that fit all given filters are returned. */
	record Filters(UUID specializationId, UUID cropId, String language, String state, String district,
			boolean availableNow, BigDecimal minRating, Integer minExperience) {
	}

	/** What the farmer needs: experts who fit rank higher, the others stay in the list. */
	record Match(UUID cropId, UUID specializationId, String language) {
	}
}
