package com.agrixpert.farms;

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
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.context.WebApplicationContext;

/** M1 acceptance: a farmer creates a farm, cycle and activity with a photo; only the owner sees them. */
@IntegrationTest
class FarmDataTest {

	static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1,
			1, 0, 0, 1, 0, 1, 0, 0 };

	static final String FARM = """
			{"name":"Home field","state":"Maharashtra","district":"Pune","taluka":"Haveli","village":"Wagholi",
			 "area":2.5,"areaUnit":"ACRE","soilType":"BLACK","irrigationType":"DRIP","waterSource":"BOREWELL",
			 "tenure":"OWNED"}""";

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
	void farmerCreatesFarmCycleAndActivityWithPhoto_andOnlyTheOwnerSeesThem() {
		User owner = users.farmer();
		User other = users.farmer();

		Response farm = api.post("/api/v1/farms", FARM, owner.token());
		assertThat(farm.status()).as(farm.toString()).isEqualTo(201);
		String farmId = farm.json("$.id");
		assertThat((String) farm.json("$.farmCode")).matches("FRM-\\d{6}");

		Response cycle = api.post("/api/v1/farms/" + farmId + "/cycles", """
				{"cropId":"%s","variety":"Bt hybrid","area":2,"areaUnit":"ACRE","sowingDate":"%s","stage":"VEGETATIVE"}"""
			.formatted(cropId("COTTON", owner), today().minusDays(30)), owner.token());
		assertThat(cycle.status()).as(cycle.toString()).isEqualTo(201);
		String cycleId = cycle.json("$.id");
		assertThat((String) cycle.json("$.crop.names.hi")).isEqualTo("कपास");
		assertThat((String) cycle.json("$.crop.names.mr")).isEqualTo("कापूस");

		String uploadId = uploadPhoto(owner, JPEG);
		Response activity = api.post("/api/v1/cycles/" + cycleId + "/activities", """
				{"type":"OBSERVATION","activityDate":"%s","notes":"Yellow leaves","photoUploadId":"%s"}"""
			.formatted(today(), uploadId), owner.token());
		assertThat(activity.status()).as(activity.toString()).isEqualTo(201);
		assertThat((String) activity.json("$.photoUrl")).startsWith("https://fake-s3.test/get/media/crop-activity-photo/");

		List<String> timeline = api.get("/api/v1/cycles/" + cycleId + "/activities", owner.token()).json("$[*].notes");
		assertThat(timeline).containsExactly("Yellow leaves");

		// Another farmer cannot see or change any of it, and cannot tell it exists.
		assertThat(api.get("/api/v1/farms/" + farmId, other.token()).status()).isEqualTo(404);
		assertThat(api.get("/api/v1/farms/" + farmId + "/cycles", other.token()).status()).isEqualTo(404);
		assertThat(api.get("/api/v1/cycles/" + cycleId, other.token()).status()).isEqualTo(404);
		assertThat(api.get("/api/v1/cycles/" + cycleId + "/activities", other.token()).status()).isEqualTo(404);
		assertThat(api.post("/api/v1/cycles/" + cycleId + "/activities", """
				{"type":"IRRIGATION","activityDate":"%s"}""".formatted(today()), other.token()).status()).isEqualTo(404);
		assertThat(api.put("/api/v1/farms/" + farmId, FARM, other.token()).status()).isEqualTo(404);
		assertThat((List<?>) api.get("/api/v1/farms", other.token()).json("$")).isEmpty();

		// Experts have no access to farmer endpoints (consultation-based access comes in M4).
		assertThat(api.get("/api/v1/farms", users.expert().token()).status()).isEqualTo(403);

		// Farm Health Record entries were written in the same transactions.
		List<String> events = jdbc.sql("select event_type from farm_events where farm_id = :f order by occurred_at")
			.param("f", UUID.fromString(farmId))
			.query(String.class)
			.list();
		assertThat(events).containsExactly("FARM_CREATED", "CROP_CYCLE_STARTED", "ACTIVITY_LOGGED");
	}

	@Test
	void retriedCreateWithSameClientIdReturnsTheFirstFarm() {
		User farmer = users.farmer();
		String body = FARM.replace("{", "{\"id\":\"" + UUID.randomUUID() + "\",");
		Response first = api.post("/api/v1/farms", body, farmer.token());
		Response retry = api.post("/api/v1/farms", body, farmer.token());
		assertThat(first.status()).isEqualTo(201);
		assertThat(retry.status()).isEqualTo(200);
		assertThat((String) retry.json("$.farmCode")).isEqualTo(first.json("$.farmCode"));
		assertThat((List<?>) api.get("/api/v1/farms", farmer.token()).json("$")).hasSize(1);

		// The same id from another farmer is a conflict, not a leak of the first farm.
		assertThat(api.post("/api/v1/farms", body, users.farmer().token()).status()).isEqualTo(409);
	}

	@Test
	void uploadsAreCheckedBeforeTheyAreAttached() {
		User farmer = users.farmer();
		String cycleId = newCycle(farmer);
		String activities = "/api/v1/cycles/" + cycleId + "/activities";
		String body = """
				{"type":"OBSERVATION","activityDate":"%s","photoUploadId":"%%s"}""".formatted(today());

		// Declared as a JPEG but the bytes are text.
		String fake = uploadPhoto(farmer, "not really a picture".getBytes());
		assertThat((String) api.post(activities, body.formatted(fake), farmer.token()).json("$.code"))
			.isEqualTo("UPLOAD_INVALID_TYPE");

		// URL issued but nothing uploaded.
		String missing = presign(farmer).json("$.uploadId");
		assertThat((String) api.post(activities, body.formatted(missing), farmer.token()).json("$.code"))
			.isEqualTo("UPLOAD_MISSING");

		// Someone else's upload.
		String foreign = uploadPhoto(users.farmer(), JPEG);
		assertThat((String) api.post(activities, body.formatted(foreign), farmer.token()).json("$.code"))
			.isEqualTo("UPLOAD_NOT_FOUND");

		// One upload, one record.
		String good = uploadPhoto(farmer, JPEG);
		assertThat(api.post(activities, body.formatted(good), farmer.token()).status()).isEqualTo(201);
		assertThat((String) api.post(activities, body.formatted(good), farmer.token()).json("$.code"))
			.isEqualTo("UPLOAD_ALREADY_USED");

		// Type and size limits are enforced when the URL is requested.
		assertThat((String) api.post("/api/v1/uploads/presign", """
				{"purpose":"CROP_ACTIVITY_PHOTO","contentType":"video/mp4","sizeBytes":1000}""", farmer.token())
			.json("$.code")).isEqualTo("UPLOAD_INVALID_TYPE");
		assertThat((String) api.post("/api/v1/uploads/presign", """
				{"purpose":"CROP_ACTIVITY_PHOTO","contentType":"image/jpeg","sizeBytes":99000000}""", farmer.token())
			.json("$.code")).isEqualTo("UPLOAD_TOO_LARGE");
		assertThat(api.post("/api/v1/uploads/presign", """
				{"purpose":"CROP_ACTIVITY_PHOTO","contentType":"image/jpeg","sizeBytes":1000}""", users.expert().token())
			.status()).isEqualTo(403);
	}

	@Test
	void gpsCoordinatesNeedLocationConsent() {
		User farmer = users.farmer();
		String withGps = FARM.replace("{", "{\"latitude\":18.5793,\"longitude\":73.9787,");
		assertThat((String) api.post("/api/v1/farms", withGps, farmer.token()).json("$.code"))
			.isEqualTo("LOCATION_CONSENT_REQUIRED");
		users.grantConsent(farmer, "LOCATION");
		Response saved = api.post("/api/v1/farms", withGps, farmer.token());
		assertThat(saved.status()).isEqualTo(201);
		assertThat((Double) saved.json("$.latitude")).isEqualTo(18.5793);
	}

	@Test
	void closedCycleTakesNoNewActivities_andFutureDatesAreRejected() {
		User farmer = users.farmer();
		String cycleId = newCycle(farmer);
		assertThat((String) api.post("/api/v1/cycles/" + cycleId + "/activities", """
				{"type":"IRRIGATION","activityDate":"%s"}""".formatted(today().plusDays(2)), farmer.token())
			.json("$.code")).isEqualTo("DATE_INVALID");

		Response closed = api.post("/api/v1/cycles/" + cycleId + "/close", """
				{"yieldQuantity":12.5,"yieldUnit":"QUINTAL","costInr":40000,"revenueInr":90000}""", farmer.token());
		assertThat(closed.status()).as(closed.toString()).isEqualTo(200);
		assertThat((String) closed.json("$.status")).isEqualTo("CLOSED");
		assertThat((String) closed.json("$.stage")).isEqualTo("HARVESTED");

		assertThat((String) api.post("/api/v1/cycles/" + cycleId + "/activities", """
				{"type":"IRRIGATION","activityDate":"%s"}""".formatted(today()), farmer.token())
			.json("$.code")).isEqualTo("CYCLE_CLOSED");
	}

	@Test
	void archivedFarmDisappearsButItsHistoryIsKept() {
		User farmer = users.farmer();
		String farmId = api.post("/api/v1/farms", FARM, farmer.token()).json("$.id");
		assertThat(api.delete("/api/v1/farms/" + farmId, farmer.token()).status()).isEqualTo(204);
		assertThat(api.get("/api/v1/farms/" + farmId, farmer.token()).status()).isEqualTo(404);
		long rows = jdbc.sql("select count(*) from farms where id = :f").param("f", UUID.fromString(farmId))
			.query(Long.class).single();
		long audited = jdbc.sql("select count(*) from audit_logs where action = 'farm.archived' and entity_id = :f")
			.param("f", farmId).query(Long.class).single();
		assertThat(rows).isEqualTo(1);
		assertThat(audited).isEqualTo(1);
	}

	@Test
	void soilReportPdfIsStoredAndListedWithASignedLink() {
		User farmer = users.farmer();
		String farmId = api.post("/api/v1/farms", FARM, farmer.token()).json("$.id");
		Response presign = api.post("/api/v1/uploads/presign", """
				{"purpose":"SOIL_REPORT","contentType":"application/pdf","sizeBytes":2000}""", farmer.token());
		storage.upload(URI.create(presign.json("$.uploadUrl")), "%PDF-1.7\n%âãÏÓ\n1 0 obj\n".getBytes());
		Response report = api.post("/api/v1/farms/" + farmId + "/soil-reports", """
				{"uploadId":"%s","reportDate":"%s","notes":"pH 7.8"}""".formatted((String) presign.json("$.uploadId"),
				today().minusDays(10)), farmer.token());
		assertThat(report.status()).as(report.toString()).isEqualTo(201);
		assertThat((List<String>) api.get("/api/v1/farms/" + farmId + "/soil-reports", farmer.token()).json("$[*].notes"))
			.containsExactly("pH 7.8");
	}

	private String newCycle(User farmer) {
		String farmId = api.post("/api/v1/farms", FARM, farmer.token()).json("$.id");
		return api.post("/api/v1/farms/" + farmId + "/cycles", """
				{"cropId":"%s","area":1,"areaUnit":"ACRE","sowingDate":"%s","stage":"SOWING"}"""
			.formatted(cropId("ONION", farmer), today().minusDays(5)), farmer.token()).json("$.id");
	}

	private String cropId(String code, User user) {
		List<String> ids = api.get("/api/v1/crops", user.token()).json("$[?(@.code == '" + code + "')].id");
		return ids.getFirst();
	}

	private Response presign(User farmer) {
		return api.post("/api/v1/uploads/presign", """
				{"purpose":"CROP_ACTIVITY_PHOTO","contentType":"image/jpeg","sizeBytes":20}""", farmer.token());
	}

	private String uploadPhoto(User farmer, byte[] content) {
		Response presign = presign(farmer);
		assertThat(presign.status()).as(presign.toString()).isEqualTo(201);
		storage.upload(URI.create(presign.json("$.uploadUrl")), content);
		return presign.json("$.uploadId");
	}

	private static LocalDate today() {
		return LocalDate.now(ZoneId.of("Asia/Kolkata"));
	}
}
