package com.agrixpert.experts;

import static org.assertj.core.api.Assertions.assertThat;

import com.agrixpert.support.Api;
import com.agrixpert.support.Api.Response;
import com.agrixpert.support.IntegrationTest;
import com.agrixpert.support.TestUsers;
import com.agrixpert.support.TestUsers.User;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.context.WebApplicationContext;

/** M3: farmers find verified experts, filtered and ranked by the published rules (spec 3.7, 3.8). */
@IntegrationTest
class ExpertSearchTest {

	@Autowired
	WebApplicationContext context;

	@Autowired
	TestUsers users;

	@Autowired
	JdbcClient jdbc;

	Api api;
	User farmer;
	/** Every test uses its own state name, so experts of other tests do not show up. */
	String state;

	@BeforeEach
	void setUp() {
		api = new Api(context);
		farmer = users.farmer();
		state = "State-" + UUID.randomUUID();
	}

	@Test
	void rankingFollowsTheWeights() {
		// Each expert is better than the next one on a heavier factor, and worse on all lighter ones.
		Expert none = expert("A none", "WEED_SCIENCE", "WHEAT", "ta", 40);
		Expert language = expert("B language", "WEED_SCIENCE", "WHEAT", "mr", 1);
		Expert type = expert("C type", "ENTOMOLOGY", "WHEAT", "ta", 1);
		Expert crop = expert("D crop", "WEED_SCIENCE", "ONION", "ta", 1);
		Expert all = expert("E all", "ENTOMOLOGY", "ONION", "mr", 1);

		String match = "&matchCropId=" + id("crops", "ONION") + "&matchSpecializationId="
				+ id("specializations", "ENTOMOLOGY") + "&matchLanguage=mr";
		assertThat(search(match)).containsExactly(all.id, crop.id, type.id, language.id, none.id);
		// With nothing to match, experience decides; then the name.
		assertThat(search("").getFirst()).isEqualTo(none.id);
		// Paging continues where the last page stopped.
		assertThat(search(match + "&limit=2&offset=2")).containsExactly(type.id, language.id);
	}

	@Test
	void ratingCountsOnlyWithEnoughReviews() {
		Expert good = expert("Good", "AGRONOMY", "ONION", "hi", 5);
		Expert unproven = expert("A few reviews", "AGRONOMY", "ONION", "hi", 5);
		Expert poor = expert("A poor", "AGRONOMY", "ONION", "hi", 5);
		rate(good, "4.8", 10);
		rate(unproven, "5.0", 1);
		rate(poor, "1.5", 10);
		assertThat(search("")).containsExactly(good.id, unproven.id, poor.id);
		assertThat(search("&minRating=4")).containsExactly(good.id, unproven.id);
	}

	@Test
	void filtersLeaveOutExpertsWhoDoNotFit() {
		Expert pune = expert("Pune", "ENTOMOLOGY", "ONION", "mr", 12);
		Expert nashik = expert("Nashik", "SOIL_SCIENCE", "WHEAT", "hi", 3);
		jdbc.sql("update experts set district = 'Nashik' where id = :id").param("id", UUID.fromString(nashik.id)).update();

		assertThat(search("&specializationId=" + id("specializations", "ENTOMOLOGY"))).containsExactly(pune.id);
		assertThat(search("&cropId=" + id("crops", "WHEAT"))).containsExactly(nashik.id);
		assertThat(search("&language=mr")).containsExactly(pune.id);
		assertThat(search("&district=nashik")).containsExactly(nashik.id);
		assertThat(search("&minExperience=10")).containsExactly(pune.id);
		assertThat(search("&availableNow=true")).isEmpty();
		assertThat(api.get("/api/v1/experts?minRating=9", farmer.token()).status()).isEqualTo(400);
		assertThat(api.get("/api/v1/experts?limit=500", farmer.token()).status()).isEqualTo(400);
	}

	@Test
	void availabilityFollowsStatusAndWorkingHours() {
		Expert expert = expert("Asha", "AGRONOMY", "ONION", "hi", 5);
		assertThat((String) profile(expert).json("$.availability")).isEqualTo("OFFLINE");

		// No fixed hours: the chosen status counts at any time.
		setAvailability(expert, "AVAILABLE", "");
		assertThat((String) profile(expert).json("$.availability")).isEqualTo("AVAILABLE");
		assertThat(search("&availableNow=true")).containsExactly(expert.id);
		setAvailability(expert, "BUSY", "");
		assertThat((String) profile(expert).json("$.availability")).isEqualTo("BUSY");
		assertThat(search("&availableNow=true")).isEmpty();

		// Working only on another weekday: offline now, with the next start.
		ZonedDateTime later = Instant.now().atZone(ZoneId.of("Asia/Kolkata")).plusDays(3);
		setAvailability(expert, "AVAILABLE", """
				{"weekday":%d,"from":"09:00","to":"17:30"}""".formatted(later.getDayOfWeek().getValue()));
		Response offline = profile(expert);
		assertThat((String) offline.json("$.availability")).isEqualTo("OFFLINE");
		assertThat(Instant.parse(offline.json("$.nextAvailableAt")))
			.isEqualTo(later.toLocalDate().atTime(9, 0).atZone(later.getZone()).toInstant());
		assertThat((String) offline.json("$.workingHours[0].to")).startsWith("17:30");
		assertThat(search("&availableNow=true")).isEmpty();
		// The expert still sees their own choice.
		assertThat((String) api.get("/api/v1/experts/me", expert.user.token()).json("$.availability.status"))
			.isEqualTo("AVAILABLE");
	}

	@Test
	void availabilityIsValidated_andOnlyForVerifiedExperts() {
		Expert expert = expert("Asha", "AGRONOMY", "ONION", "hi", 5);
		String day = "{\"weekday\":1,\"from\":\"09:00\",\"to\":\"17:00\"}";
		assertThat((String) putAvailability(expert.user, "BUSY", day + "," + day).json("$.code"))
			.isEqualTo("WORKING_HOURS_INVALID");
		assertThat((String) putAvailability(expert.user, "BUSY", "{\"weekday\":1,\"from\":\"17:00\",\"to\":\"09:00\"}")
			.json("$.code")).isEqualTo("WORKING_HOURS_INVALID");
		assertThat(putAvailability(expert.user, "BUSY", "{\"weekday\":8,\"from\":\"09:00\",\"to\":\"17:00\"}").status())
			.isEqualTo(400);
		assertThat((String) putAvailability(users.expert(), "BUSY", "").json("$.code")).isEqualTo("EXPERT_NOT_VERIFIED");
		assertThat(putAvailability(farmer, "BUSY", "").status()).isEqualTo(403);
	}

	@Test
	void rankingIsPublishedMostImportantFirst() {
		Response ranking = api.get("/api/v1/experts/ranking", farmer.token());
		assertThat((List<String>) ranking.json("$.factors[*].factor")).containsExactly("CROP", "SPECIALIZATION",
				"LANGUAGE", "AVAILABILITY", "RATING", "RESPONSE_TIME", "EXPERIENCE");
		assertThat(((List<Integer>) ranking.json("$.factors[*].weight")).stream().mapToInt(i -> i).sum()).isEqualTo(100);
	}

	private Expert expert(String name, String specialization, String crop, String language, int years) {
		User user = users.expert();
		Response saved = api.put("/api/v1/experts/me/profile", """
				{"name":"%s","yearsExperience":%d,"bio":"Bio","state":"%s","district":"Pune","languages":["%s"],
				 "specializationIds":["%s"],"cropIds":["%s"],
				 "qualifications":[{"degree":"M.Sc.","institution":"MPKV"}]}"""
			.formatted(name, years, state, language, id("specializations", specialization), id("crops", crop)),
				user.token());
		assertThat(saved.status()).as(saved.toString()).isEqualTo(200);
		String id = saved.json("$.profile.id");
		jdbc.sql("update experts set verification_status = 'VERIFIED', verified_at = now() where id = :id")
			.param("id", UUID.fromString(id))
			.update();
		return new Expert(id, user);
	}

	private void rate(Expert expert, String average, int reviews) {
		jdbc.sql("update experts set average_rating = cast(:avg as numeric), review_count = :n where id = :id")
			.param("avg", average)
			.param("n", reviews)
			.param("id", UUID.fromString(expert.id))
			.update();
	}

	private Response putAvailability(User user, String status, String days) {
		return api.put("/api/v1/experts/availability", "{\"status\":\"%s\",\"workingHours\":[%s]}".formatted(status, days),
				user.token());
	}

	private void setAvailability(Expert expert, String status, String days) {
		Response saved = putAvailability(expert.user, status, days);
		assertThat(saved.status()).as(saved.toString()).isEqualTo(200);
	}

	private Response profile(Expert expert) {
		return api.get("/api/v1/experts/" + expert.id, farmer.token());
	}

	private List<String> search(String params) {
		Response found = api.get("/api/v1/experts?state=" + state + params, farmer.token());
		assertThat(found.status()).as(found.toString()).isEqualTo(200);
		return found.json("$[*].id");
	}

	private String id(String table, String code) {
		return jdbc.sql("select id from " + table + " where code = :code").param("code", code).query(UUID.class).single()
			.toString();
	}

	private record Expert(String id, User user) {
	}
}
