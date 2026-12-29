package com.agrixpert.problems;

import static org.assertj.core.api.Assertions.assertThat;

import com.agrixpert.media.internal.FakeObjectStorage;
import com.agrixpert.support.Api;
import com.agrixpert.support.Api.Response;
import com.agrixpert.support.IntegrationTest;
import com.agrixpert.support.TestUsers;
import com.agrixpert.support.TestUsers.User;
import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.context.WebApplicationContext;

/** M3: a farmer reports a problem and gets a suggested expert type from fixed rules (spec 3.4, 3.5). */
@IntegrationTest
class ProblemReportingTest {

	static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1,
			1, 0, 0, 1, 0, 1, 0, 0 };

	@Autowired
	WebApplicationContext context;

	@Autowired
	TestUsers users;

	@Autowired
	FakeObjectStorage storage;

	@Autowired
	JdbcClient jdbc;

	Api api;

	@BeforeEach
	void setUp() {
		api = new Api(context);
	}

	@Test
	void everyCategoryHasQuestionsAndNamesInAllLanguages() {
		List<Map<String, Object>> categories = api.get("/api/v1/problem-categories", users.farmer().token()).json("$");
		assertThat(categories).hasSize(14);
		for (Map<String, Object> category : categories) {
			assertThat(((Map<?, ?>) category.get("names")).keySet()).as("%s", category.get("code"))
				.isEqualTo(java.util.Set.of("en", "hi", "mr"));
			List<Map<String, Object>> questions = cast(category.get("questions"));
			assertThat(questions).as("%s", category.get("code")).hasSizeBetween(2, 4);
			for (Map<String, Object> question : questions) {
				List<Map<String, Object>> options = cast(question.get("options"));
				assertThat(options).as("%s", question.get("code")).hasSizeGreaterThan(1)
					.allSatisfy(o -> assertThat(((Map<?, ?>) o.get("names")).keySet()).hasSize(3));
			}
		}
	}

	@Test
	void farmerReportsProblem_andOnlyTheyCanReadIt() {
		User farmer = users.farmer();
		users.grantConsent(farmer, "EXPERT_TYPE_SUGGESTION");
		String cycleId = newCycle(farmer, "COTTON");
		String first = uploadPhoto(farmer);
		String second = uploadPhoto(farmer);

		Response created = api.post("/api/v1/problems", """
				{"cycleId":"%s","categoryId":"%s","description":"  Spots on leaves ","photoUploadIds":["%s","%s"],
				 "answers":{"SPREAD":"PATCHES","DISEASE_SIGN":"SPOTS"}}"""
			.formatted(cycleId, categoryId("DISEASE", farmer), first, second), farmer.token());
		assertThat(created.status()).as(created.toString()).isEqualTo(201);
		assertThat((String) created.json("$.description")).isEqualTo("Spots on leaves");
		assertThat((String) created.json("$.crop.code")).isEqualTo("COTTON");
		assertThat((String) created.json("$.suggestedType.suggested.code")).isEqualTo("PLANT_PATHOLOGY");
		assertThat((List<?>) created.json("$.photoUrls")).hasSize(2);
		// In the order the questions are asked, with labels.
		assertThat((List<String>) created.json("$.answers[*].questionCode")).containsExactly("DISEASE_SIGN", "SPREAD");
		assertThat((String) created.json("$.answers[1].answer.en")).isEqualTo("Some patches");

		String id = created.json("$.id");
		Response read = api.get("/api/v1/problems/" + id, farmer.token());
		assertThat(read.status()).isEqualTo(200);
		assertThat((String) read.json("$.createdAt")).isEqualTo(created.json("$.createdAt"));
		assertThat((String) api.get("/api/v1/problems/" + id + "/suggested-type", farmer.token())
			.json("$.suggested.code")).isEqualTo("PLANT_PATHOLOGY");
		assertThat((List<String>) api.get("/api/v1/problems", farmer.token()).json("$[*].id")).containsExactly(id);
		assertThat((List<String>) api.get("/api/v1/problems?cycleId=" + cycleId, farmer.token()).json("$[*].id"))
			.containsExactly(id);
		assertThat((List<?>) api.get("/api/v1/problems?cycleId=" + UUID.randomUUID(), farmer.token()).json("$"))
			.isEmpty();

		User other = users.farmer();
		assertThat(api.get("/api/v1/problems/" + id, other.token()).status()).isEqualTo(404);
		assertThat(api.get("/api/v1/problems/" + id + "/suggested-type", other.token()).status()).isEqualTo(404);
		assertThat((List<?>) api.get("/api/v1/problems", other.token()).json("$")).isEmpty();
		assertThat(api.get("/api/v1/problems/" + id, users.expert().token()).status()).isEqualTo(403);

		assertThat(jdbc.sql("""
				select count(*) from farm_events where event_type = 'PROBLEM_REPORTED' and entity_id = :id
				and payload ->> 'category' = 'DISEASE'""").param("id", UUID.fromString(id)).query(Long.class).single())
			.isEqualTo(1);
	}

	@Test
	void suggestionDependsOnCategoryAndCrop_withAGeneralFallback() {
		User farmer = users.farmer();
		users.grantConsent(farmer, "EXPERT_TYPE_SUGGESTION");
		String cotton = newCycle(farmer, "COTTON");
		String mango = newCycle(farmer, "MANGO");
		assertThat(suggested(farmer, cotton, "PEST")).containsExactly("ENTOMOLOGY");
		assertThat(suggested(farmer, cotton, "GROWTH")).containsExactly("AGRONOMY", "SEED_SCIENCE");
		// The crop's own rules replace the general ones.
		assertThat(suggested(farmer, mango, "GROWTH")).containsExactly("HORTICULTURE", "AGRONOMY");
		assertThat(suggested(farmer, mango, "PEST")).containsExactly("ENTOMOLOGY");
		assertThat(suggested(farmer, cotton, "OTHER")).containsExactly("AGRONOMY");
	}

	@Test
	void noSuggestionWithoutTheFarmersConsent() {
		User farmer = users.farmer();
		Response created = api.post("/api/v1/problems",
				body(null, newCycle(farmer, "COTTON"), categoryId("PEST", farmer), "{}", uploadPhoto(farmer)),
				farmer.token());
		assertThat(created.status()).as(created.toString()).isEqualTo(201);
		assertThat(created.body()).doesNotContain("ENTOMOLOGY");
		assertThat((String) api.get("/api/v1/problems/" + created.json("$.id") + "/suggested-type", farmer.token())
			.json("$.code")).isEqualTo("SUGGESTION_CONSENT_REQUIRED");
	}

	@Test
	void retriedReportReturnsTheFirstOne() {
		User farmer = users.farmer();
		String body = body(UUID.randomUUID(), newCycle(farmer, "ONION"), categoryId("PEST", farmer), "{}",
				uploadPhoto(farmer));
		assertThat(api.post("/api/v1/problems", body, farmer.token()).status()).isEqualTo(201);
		assertThat(api.post("/api/v1/problems", body, farmer.token()).status()).isEqualTo(200);
		assertThat((List<?>) api.get("/api/v1/problems", farmer.token()).json("$")).hasSize(1);
		assertThat((String) api.post("/api/v1/problems", body, users.farmer().token()).json("$.code"))
			.isEqualTo("ID_CONFLICT");
	}

	@Test
	void invalidReportsAreRejected_andLeaveNothingBehind() {
		User farmer = users.farmer();
		String cycleId = newCycle(farmer, "ONION");
		String pest = categoryId("PEST", farmer);
		String photo = uploadPhoto(farmer);

		// Someone else's cycle, unknown category, an answer from another category, an unknown option.
		assertThat(code(farmer, body(null, newCycle(users.farmer(), "ONION"), pest, "{}", photo)))
			.isEqualTo("CYCLE_NOT_FOUND");
		assertThat(code(farmer, body(null, cycleId, UUID.randomUUID().toString(), "{}", photo)))
			.isEqualTo("PROBLEM_CATEGORY_NOT_FOUND");
		assertThat(code(farmer, body(null, cycleId, pest, "{\"MACHINE_TYPE\":\"PUMP\"}", photo)))
			.isEqualTo("PROBLEM_ANSWER_INVALID");
		assertThat(code(farmer, body(null, cycleId, pest, "{\"SPREAD\":\"NOWHERE\"}", photo)))
			.isEqualTo("PROBLEM_ANSWER_INVALID");

		// 1 to 5 photos, each used once and uploaded for this purpose by this farmer.
		assertThat(code(farmer, body(null, cycleId, pest, "{}"))).isEqualTo("VALIDATION_FAILED");
		String[] six = IntStream.range(0, 6).mapToObj(i -> UUID.randomUUID().toString()).toArray(String[]::new);
		assertThat(code(farmer, body(null, cycleId, pest, "{}", six))).isEqualTo("VALIDATION_FAILED");
		assertThat(code(farmer, body(null, cycleId, pest, "{}", photo, photo))).isEqualTo("UPLOAD_ALREADY_USED");
		assertThat(code(farmer, body(null, cycleId, pest, "{}", uploadPhoto(users.farmer()))))
			.isEqualTo("UPLOAD_NOT_FOUND");
		assertThat(api.post("/api/v1/problems", body(null, cycleId, pest, "{}", photo), users.expert().token()).status())
			.isEqualTo(403);

		assertThat((List<?>) api.get("/api/v1/problems", farmer.token()).json("$")).isEmpty();
		// The failed attempts did not use up the photo.
		assertThat(api.post("/api/v1/problems", body(null, cycleId, pest, "{}", photo), farmer.token()).status())
			.isEqualTo(201);
	}

	private List<String> suggested(User farmer, String cycleId, String category) {
		Response created = api.post("/api/v1/problems",
				body(null, cycleId, categoryId(category, farmer), "{}", uploadPhoto(farmer)), farmer.token());
		assertThat(created.status()).as(created.toString()).isEqualTo(201);
		List<String> codes = new java.util.ArrayList<>();
		codes.add(created.json("$.suggestedType.suggested.code"));
		codes.addAll(created.<List<String>>json("$.suggestedType.alternatives[*].code"));
		return codes;
	}

	private String code(User farmer, String body) {
		return api.post("/api/v1/problems", body, farmer.token()).json("$.code");
	}

	private static String body(UUID id, String cycleId, String categoryId, String answers, String... photos) {
		return """
				{"id":%s,"cycleId":"%s","categoryId":"%s","answers":%s,"photoUploadIds":[%s]}""".formatted(
				id == null ? "null" : "\"" + id + "\"", cycleId, categoryId, answers,
				java.util.Arrays.stream(photos).map(p -> "\"" + p + "\"").collect(Collectors.joining(",")));
	}

	private String newCycle(User farmer, String crop) {
		String farmId = api.post("/api/v1/farms", """
				{"name":"Home field","state":"Maharashtra","district":"Pune","taluka":"Haveli","village":"Wagholi",
				 "area":2.5,"areaUnit":"ACRE"}""", farmer.token()).json("$.id");
		return api.post("/api/v1/farms/" + farmId + "/cycles", """
				{"cropId":"%s","area":1,"areaUnit":"ACRE","sowingDate":"%s","stage":"VEGETATIVE"}"""
			.formatted(idOf("/api/v1/crops", crop, farmer), LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(20)),
				farmer.token()).json("$.id");
	}

	private String categoryId(String code, User user) {
		return idOf("/api/v1/problem-categories", code, user);
	}

	private String idOf(String path, String code, User user) {
		return api.get(path, user.token()).<List<String>>json("$[?(@.code == '" + code + "')].id").getFirst();
	}

	private String uploadPhoto(User farmer) {
		Response presign = api.post("/api/v1/uploads/presign", """
				{"purpose":"PROBLEM_PHOTO","contentType":"image/jpeg","sizeBytes":20}""", farmer.token());
		assertThat(presign.status()).as(presign.toString()).isEqualTo(201);
		storage.upload(URI.create(presign.json("$.uploadUrl")), JPEG);
		return presign.json("$.uploadId");
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> cast(Object value) {
		return (List<Map<String, Object>>) value;
	}
}
