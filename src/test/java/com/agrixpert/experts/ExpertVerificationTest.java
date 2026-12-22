package com.agrixpert.experts;

import static org.assertj.core.api.Assertions.assertThat;

import com.agrixpert.media.internal.FakeObjectStorage;
import com.agrixpert.support.Api;
import com.agrixpert.support.Api.Response;
import com.agrixpert.support.IntegrationTest;
import com.agrixpert.support.TestUsers;
import com.agrixpert.support.TestUsers.User;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.context.WebApplicationContext;

/**
 * M2 acceptance: an expert uploads documents, an admin approves, and an unverified expert is not
 * discoverable. Also covers the other decisions, audit logging and access control.
 */
@IntegrationTest
class ExpertVerificationTest {

	static final byte[] PDF = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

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
	void expertUploadsDocuments_adminApproves_andOnlyThenFarmersCanFindThem() {
		User expert = users.expert();
		User farmer = users.farmer();
		User admin = users.admin();

		String expertId = saveProfile(expert);
		String idDoc = addDocument(expert, "GOVERNMENT_ID");
		addDocument(expert, "EDUCATION");

		Response submitted = api.post("/api/v1/experts/me/submit", "{}", expert.token());
		assertThat(submitted.status()).as(submitted.toString()).isEqualTo(200);
		assertThat((String) submitted.json("$.status")).isEqualTo("PENDING");
		assertThat((Boolean) submitted.json("$.editable")).isFalse();

		// Pending: not discoverable, and the profile is locked.
		assertThat(directoryIds(farmer)).doesNotContain(expertId);
		assertThat(api.get("/api/v1/experts/" + expertId, farmer.token()).status()).isEqualTo(404);
		Response locked = api.put("/api/v1/experts/me/profile", profileJson(), expert.token());
		assertThat(locked.status()).isEqualTo(409);
		assertThat((String) locked.json("$.code")).isEqualTo("PROFILE_LOCKED");

		// Admin sees it in the queue and opens the ID document; the view is audit-logged.
		List<String> queue = api.get("/api/v1/admin/experts", admin.token()).json("$[*].id");
		assertThat(queue).contains(expertId);
		Response link = api.post("/api/v1/admin/experts/" + expertId + "/documents/" + idDoc + "/link", "{}",
				admin.token());
		assertThat(link.status()).as(link.toString()).isEqualTo(200);
		assertThat((String) link.json("$.url")).startsWith("https://fake-s3.test/get/documents/expert-document/");
		assertThat(auditCount("expert.document.viewed", "expert_document", idDoc, admin)).isEqualTo(1);

		// Approving needs the government ID to be checked.
		Response noIdCheck = api.post("/api/v1/admin/experts/" + expertId + "/review",
				"{\"action\":\"APPROVE\",\"checkedDocumentIds\":[]}", admin.token());
		assertThat((String) noIdCheck.json("$.code")).isEqualTo("ID_CHECK_REQUIRED");

		Response approved = api.post("/api/v1/admin/experts/" + expertId + "/review",
				"{\"action\":\"APPROVE\",\"checkedDocumentIds\":[\"%s\"]}".formatted(idDoc), admin.token());
		assertThat(approved.status()).as(approved.toString()).isEqualTo(200);
		assertThat((String) approved.json("$.status")).isEqualTo("VERIFIED");
		assertThat(auditCount("expert.verification.approve", "expert", expertId, admin)).isEqualTo(1);

		// Verified: discoverable, with a badge listing what was checked and no contact details.
		assertThat(directoryIds(farmer)).contains(expertId);
		// Nobody can pick themselves, whichever role they are signed in with.
		assertThat(directoryIds(expert)).doesNotContain(expertId);
		Response profile = api.get("/api/v1/experts/" + expertId, farmer.token());
		assertThat(profile.status()).isEqualTo(200);
		assertThat((List<String>) profile.json("$.verifiedDocumentTypes")).containsExactly("GOVERNMENT_ID");
		assertThat(profile.body()).doesNotContain("mobile").doesNotContain("expert@example.com");

		// Filters: matching language finds them, another language does not.
		assertThat(ids(api.get("/api/v1/experts?language=hi", farmer.token()))).contains(expertId);
		assertThat(ids(api.get("/api/v1/experts?language=ta", farmer.token()))).doesNotContain(expertId);
	}

	@Test
	void requestDocuments_rejectAndSuspend_needAReason_andAreShownToTheExpert() {
		User expert = users.expert();
		User farmer = users.farmer();
		User admin = users.admin();
		String expertId = saveProfile(expert);
		String idDoc = addDocument(expert, "GOVERNMENT_ID");
		addDocument(expert, "EDUCATION");
		api.post("/api/v1/experts/me/submit", "{}", expert.token());

		Response noReason = review(admin, expertId, "{\"action\":\"REQUEST_DOCUMENTS\"}");
		assertThat((String) noReason.json("$.code")).isEqualTo("REASON_REQUIRED");

		review(admin, expertId, "{\"action\":\"START_REVIEW\"}");
		Response asked = review(admin, expertId,
				"{\"action\":\"REQUEST_DOCUMENTS\",\"reason\":\"Please add your experience certificate\"}");
		assertThat((String) asked.json("$.status")).isEqualTo("NEEDS_MORE_DOCUMENTS");

		Response mine = api.get("/api/v1/experts/me", expert.token());
		assertThat((String) mine.json("$.statusNote")).isEqualTo("Please add your experience certificate");
		assertThat((Boolean) mine.json("$.editable")).isTrue();

		addDocument(expert, "PROFESSIONAL_CERTIFICATE");
		assertThat((String) api.post("/api/v1/experts/me/submit", "{}", expert.token()).json("$.status"))
			.isEqualTo("PENDING");
		review(admin, expertId, "{\"action\":\"APPROVE\",\"checkedDocumentIds\":[\"%s\"]}".formatted(idDoc));

		// Suspended experts disappear from the directory; reactivation brings them back.
		Response suspended = review(admin, expertId, "{\"action\":\"SUSPEND\",\"reason\":\"Complaint under review\"}");
		assertThat((String) suspended.json("$.status")).isEqualTo("SUSPENDED");
		assertThat(directoryIds(farmer)).doesNotContain(expertId);
		review(admin, expertId, "{\"action\":\"REACTIVATE\",\"reason\":\"Complaint resolved\"}");
		assertThat(directoryIds(farmer)).contains(expertId);

		// Decisions that do not fit the current status are refused.
		Response wrong = review(admin, expertId, "{\"action\":\"REJECT\",\"reason\":\"x\"}");
		assertThat(wrong.status()).isEqualTo(409);
		assertThat((String) wrong.json("$.code")).isEqualTo("REVIEW_NOT_ALLOWED");

		List<String> actions = jdbc.sql("""
				select action from audit_logs where entity_type = 'expert' and entity_id = :id order by occurred_at""")
			.param("id", expertId)
			.query(String.class)
			.list();
		assertThat(actions).containsExactly("expert.registered", "expert.verification.submitted",
				"expert.verification.start_review",
				"expert.verification.request_documents", "expert.verification.submitted",
				"expert.verification.approve", "expert.verification.suspend", "expert.verification.reactivate");
	}

	@Test
	void submissionNeedsProfileAndRequiredDocuments() {
		User expert = users.expert();
		Response empty = api.post("/api/v1/experts/me/submit", "{}", expert.token());
		assertThat((String) empty.json("$.code")).isEqualTo("SUBMISSION_INCOMPLETE");
		assertThat((List<String>) empty.json("$.missing")).containsExactly("PROFILE", "GOVERNMENT_ID", "EDUCATION");

		saveProfile(expert);
		addDocument(expert, "GOVERNMENT_ID");
		Response partial = api.post("/api/v1/experts/me/submit", "{}", expert.token());
		assertThat((List<String>) partial.json("$.missing")).containsExactly("EDUCATION");
	}

	@Test
	void onlyAdminsReachTheQueueAndDocuments_andOnlyExpertsUploadDocuments() {
		User expert = users.expert();
		User farmer = users.farmer();
		String expertId = saveProfile(expert);
		String doc = addDocument(expert, "GOVERNMENT_ID");

		for (User notAdmin : List.of(expert, farmer)) {
			assertThat(api.get("/api/v1/admin/experts", notAdmin.token()).status()).isEqualTo(403);
			assertThat(api.post("/api/v1/admin/experts/" + expertId + "/documents/" + doc + "/link", "{}",
					notAdmin.token()).status()).isEqualTo(403);
			assertThat(api.post("/api/v1/admin/experts/" + expertId + "/review", "{\"action\":\"APPROVE\"}",
					notAdmin.token()).status()).isEqualTo(403);
			assertThat(api.get("/api/v1/admin/audit-logs", notAdmin.token()).status()).isEqualTo(403);
		}
		Response farmerUpload = api.post("/api/v1/uploads/presign",
				"{\"purpose\":\"EXPERT_DOCUMENT\",\"contentType\":\"application/pdf\",\"sizeBytes\":100}", farmer.token());
		assertThat(farmerUpload.status()).isEqualTo(403);
		assertThat(api.get("/api/v1/experts/me", farmer.token()).status()).isEqualTo(403);
	}

	@Test
	void auditLogViewerPagesNewestFirst() {
		User admin = users.admin();
		User expert = users.expert();
		String expertId = saveProfile(expert);
		addDocument(expert, "GOVERNMENT_ID");
		addDocument(expert, "EDUCATION");
		api.post("/api/v1/experts/me/submit", "{}", expert.token());

		Response first = api.get("/api/v1/admin/audit-logs?actorId=" + expert.id() + "&limit=2", admin.token());
		assertThat(first.status()).as(first.toString()).isEqualTo(200);
		assertThat((List<String>) first.json("$.items[*].action")).containsExactly("expert.verification.submitted",
				"expert.document.added");
		String cursor = first.json("$.nextCursor");
		// MockMvc encodes the URL itself, so the cursor is passed as is.
		Response second = api.get("/api/v1/admin/audit-logs?actorId=" + expert.id() + "&limit=2&cursor=" + cursor,
				admin.token());
		assertThat(second.status()).as(second.toString()).isEqualTo(200);
		assertThat((List<String>) second.json("$.items[*].action")).containsExactly("expert.document.added",
				"expert.registered");
		assertThat((Object) second.json("$.nextCursor")).isNull();
		assertThat(expertId).isNotNull();
	}

	// ---- helpers ------------------------------------------------------------------------------

	private String saveProfile(User expert) {
		Response saved = api.put("/api/v1/experts/me/profile", profileJson(), expert.token());
		assertThat(saved.status()).as(saved.toString()).isEqualTo(200);
		return saved.json("$.profile.id");
	}

	private String profileJson() {
		String spec = api.get("/api/v1/specializations", users.farmer().token()).json("$[0].id");
		return """
				{"name":"Dr. Asha Patil","email":"expert@example.com","yearsExperience":12,
				 "bio":"Plant pathologist working with cotton and soybean farmers.","organization":"KVK Pune",
				 "state":"Maharashtra","district":"Pune","languages":["hi","mr","en"],
				 "specializationIds":["%s"],"cropIds":[],
				 "qualifications":[{"degree":"M.Sc. Agriculture","institution":"MPKV Rahuri","yearCompleted":2010}]}"""
			.formatted(spec);
	}

	private String addDocument(User expert, String type) {
		Response presign = api.post("/api/v1/uploads/presign",
				"{\"purpose\":\"EXPERT_DOCUMENT\",\"contentType\":\"application/pdf\",\"sizeBytes\":%d}".formatted(PDF.length),
				expert.token());
		assertThat(presign.status()).as(presign.toString()).isEqualTo(201);
		storage.upload(URI.create(presign.json("$.uploadUrl")), PDF);
		Response added = api.post("/api/v1/experts/me/documents",
				"{\"uploadId\":\"%s\",\"type\":\"%s\"}".formatted(presign.json("$.uploadId"), type), expert.token());
		assertThat(added.status()).as(added.toString()).isEqualTo(201);
		List<String> ids = added.json("$.documents[?(@.type == '" + type + "')].id");
		return ids.getLast();
	}

	private Response review(User admin, String expertId, String json) {
		return api.post("/api/v1/admin/experts/" + expertId + "/review", json, admin.token());
	}

	private List<String> directoryIds(User farmer) {
		return ids(api.get("/api/v1/experts", farmer.token()));
	}

	private static List<String> ids(Response response) {
		assertThat(response.status()).as(response.toString()).isEqualTo(200);
		return response.json("$[*].id");
	}

	private int auditCount(String action, String entityType, String entityId, User actor) {
		return jdbc.sql("""
				select count(*) from audit_logs
				where action = :action and entity_type = :type and entity_id = :id and actor_id = :actor""")
			.param("action", action)
			.param("type", entityType)
			.param("id", entityId)
			.param("actor", actor.id())
			.query(Integer.class)
			.single();
	}
}
