package com.agrixpert.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.agrixpert.support.Api;
import com.agrixpert.support.Api.Response;
import com.agrixpert.support.IntegrationTest;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.context.WebApplicationContext;

@IntegrationTest
class AuthFlowTest {

	static final Map<String, String> SENT = new ConcurrentHashMap<>();

	@TestConfiguration(proxyBeanMethods = false)
	static class CapturingSms {

		@Bean
		@Primary
		SmsSender capturingSmsSender() {
			return (mobile, code, language) -> SENT.put(mobile, code);
		}
	}

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	Api api;

	@BeforeEach
	void setUp() {
		api = new Api(context);
	}

	/** A random valid Indian mobile so tests never share rate-limit state. */
	static String newMobile() {
		return "9" + String.format("%09d", Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 1_000_000_000L));
	}

	Response login(String mobile, String deviceId) {
		return login(mobile, deviceId, "hi");
	}

	Response login(String mobile, String deviceId, String language) {
		return verify(mobile, deviceId, "\"language\":\"" + language + "\"");
	}

	Response loginAs(String role, String mobile, String deviceId) {
		// Skips the 30-second resend wait when a test signs in twice.
		jdbc.sql("delete from otp_challenges where mobile = :m").param("m", "+91" + mobile).update();
		return verify(mobile, deviceId, "\"role\":\"" + role + "\"");
	}

	private Response verify(String mobile, String deviceId, String extraField) {
		Response request = api.post("/api/v1/auth/otp/request", """
				{"mobile":"%s","deviceId":"%s"}""".formatted(mobile, deviceId));
		assertThat(request.status()).as(request.toString()).isEqualTo(202);
		String code = SENT.get("+91" + mobile);
		return api.post("/api/v1/auth/otp/verify", """
				{"mobile":"%s","code":"%s","deviceId":"%s","deviceName":"Test phone",%s}"""
			.formatted(mobile, code, deviceId, extraField));
	}

	static final String FARMER_PROFILE = """
			{"name":"Ramesh Patil","state":"Maharashtra","district":"Pune","taluka":"Haveli","village":"Wagholi"}""";

	@Test
	void oneNumberCanBeFarmerAndExpert_eachSignInActsInOneRole() {
		String mobile = newMobile();
		Response farmer = loginAs("FARMER", mobile, "phone");
		assertThat(farmer.status()).as(farmer.toString()).isEqualTo(200);
		assertThat((String) farmer.json("$.role")).isEqualTo("FARMER");
		String farmerAccess = farmer.json("$.accessToken");
		assertThat((Boolean) api.get("/api/v1/me", farmerAccess).json("$.registrationComplete")).isFalse();
		Response saved = api.put("/api/v1/me/farmer-profile", FARMER_PROFILE, farmerAccess);
		assertThat(saved.status()).as(saved.toString()).isEqualTo(200);
		assertThat((Boolean) saved.json("$.registrationComplete")).isTrue();

		Response expert = loginAs("EXPERT", mobile, "tablet");
		assertThat((String) expert.json("$.userId")).isEqualTo(farmer.json("$.userId"));
		assertThat((String) expert.json("$.role")).isEqualTo("EXPERT");
		String expertAccess = expert.json("$.accessToken");
		assertThat((String) api.get("/api/v1/me", expertAccess).json("$.role")).isEqualTo("EXPERT");
		assertThat((Object) api.get("/api/v1/experts/me", expertAccess).json("$.profile")).isNull();

		// Each token opens only its own role's endpoints.
		assertThat(api.put("/api/v1/me/farmer-profile", FARMER_PROFILE, expertAccess).status()).isEqualTo(403);
		assertThat(api.get("/api/v1/farms", expertAccess).status()).isEqualTo(403);
		assertThat(api.get("/api/v1/experts/me", farmerAccess).status()).isEqualTo(403);

		// Refreshing keeps the role of each session.
		assertThat((String) refresh(farmer).json("$.role")).isEqualTo("FARMER");
		assertThat((String) refresh(expert).json("$.role")).isEqualTo("EXPERT");
	}

	@Test
	void choosingTheWrongRoleAtSignInSavesNothing() {
		String mobile = newMobile();
		UUID userId = UUID.fromString(loginAs("EXPERT", mobile, "phone").json("$.userId"));
		assertThat(jdbc.sql("select (select count(*) from experts where user_id = :u)"
				+ " + (select count(*) from users where id = :u and role is not null)")
			.param("u", userId)
			.query(Long.class)
			.single()).isZero();

		Response farmer = loginAs("FARMER", mobile, "phone");
		assertThat(api.put("/api/v1/me/farmer-profile", FARMER_PROFILE, farmer.json("$.accessToken")).status())
			.isEqualTo(200);
	}

	@Test
	void accountFromAnOlderAppKeepsItsRoleAndCanAddTheOther() {
		String mobile = newMobile();
		Response old = login(mobile, "phone");
		api.post("/api/v1/me/role", """
				{"role":"FARMER"}""", old.json("$.accessToken"));
		assertThat((String) refresh(old).json("$.role")).isEqualTo("FARMER");

		assertThat((String) loginAs("EXPERT", mobile, "tablet").json("$.role")).isEqualTo("EXPERT");
		assertThat((String) refresh(old).json("$.role")).isEqualTo("FARMER");
	}

	@Test
	void suspendedExpertCanStillUseTheirFarmerAccount() {
		String mobile = newMobile();
		UUID userId = UUID.fromString(loginAs("EXPERT", mobile, "phone").json("$.userId"));
		jdbc.sql("""
				insert into experts (id, user_id, name, years_experience, bio, state, district, languages,
				                     verification_status, created_at, updated_at)
				values (gen_random_uuid(), :u, 'A', 5, 'B', 'C', 'D', array['en'], 'SUSPENDED', now(), now())""")
			.param("u", userId)
			.update();

		Response farmer = loginAs("FARMER", mobile, "phone");
		assertThat(farmer.status()).as(farmer.toString()).isEqualTo(200);
		String access = farmer.json("$.accessToken");
		assertThat(api.put("/api/v1/me/farmer-profile", FARMER_PROFILE, access).status()).isEqualTo(200);
		assertThat(api.get("/api/v1/farms", access).status()).isEqualTo(200);
	}

	@Test
	void adminsCannotSignInWithAnSmsCode() {
		assertThat(loginAs("ADMIN", newMobile(), "phone").status()).isEqualTo(403);

		String mobile = newMobile();
		UUID userId = UUID.fromString(login(mobile, "phone").json("$.userId"));
		jdbc.sql("update users set role = 'ADMIN' where id = :u").param("u", userId).update();
		for (String role : new String[] { "FARMER", "EXPERT" }) {
			Response r = loginAs(role, mobile, "tablet");
			assertThat(r.status()).as(r.toString()).isEqualTo(403);
			assertThat((String) r.json("$.code")).isEqualTo("ROLE_NOT_ALLOWED");
		}
		jdbc.sql("delete from otp_challenges where mobile = :m").param("m", "+91" + mobile).update();
		assertThat(login(mobile, "tablet").status()).isEqualTo(403);
	}

	private Response refresh(Response tokens) {
		// Within the grace window the same refresh token can be used again.
		return api.post("/api/v1/auth/refresh", """
				{"refreshToken":"%s"}""".formatted((String) tokens.json("$.refreshToken")));
	}

	@Test
	void marathiIsAccepted_andUnknownLanguagesAreRejected() {
		Response tokens = login(newMobile(), "device-1", "mr");
		assertThat(tokens.status()).as(tokens.toString()).isEqualTo(200);
		assertThat((String) tokens.json("$.language")).isEqualTo("mr");

		assertThat(login(newMobile(), "device-1", "xx").status()).isEqualTo(400);
	}

	@Test
	void farmerRegistersChoosesRoleAndCompletesProfile() {
		String mobile = newMobile();
		Response tokens = login(mobile, "device-1");
		assertThat(tokens.status()).as(tokens.toString()).isEqualTo(200);
		assertThat((String) tokens.json("$.language")).isEqualTo("hi");
		assertThat((Object) tokens.json("$.role")).isNull();
		String access = tokens.json("$.accessToken");

		Response me = api.get("/api/v1/me", access);
		assertThat(me.status()).isEqualTo(200);
		assertThat((String) me.json("$.mobile")).isEqualTo("+91" + mobile);
		assertThat((Boolean) me.json("$.registrationComplete")).isFalse();

		Response role = api.post("/api/v1/me/role", """
				{"role":"FARMER"}""", access);
		assertThat(role.status()).as(role.toString()).isEqualTo(200);

		// The old token has no role claim, so the role-guarded endpoint is forbidden until refresh.
		String profile = """
				{"name":"Ramesh Patil","state":"Maharashtra","district":"Pune","taluka":"Haveli","village":"Wagholi"}""";
		assertThat(api.put("/api/v1/me/farmer-profile", profile, access).status()).isEqualTo(403);

		Response refreshed = api.post("/api/v1/auth/refresh", """
				{"refreshToken":"%s"}""".formatted((String) tokens.json("$.refreshToken")));
		assertThat(refreshed.status()).as(refreshed.toString()).isEqualTo(200);
		assertThat((String) refreshed.json("$.role")).isEqualTo("FARMER");
		String farmerAccess = refreshed.json("$.accessToken");

		Response saved = api.put("/api/v1/me/farmer-profile", profile, farmerAccess);
		assertThat(saved.status()).as(saved.toString()).isEqualTo(200);
		assertThat((Boolean) saved.json("$.registrationComplete")).isTrue();
		assertThat((String) saved.json("$.farmerProfile.village")).isEqualTo("Wagholi");

		// Older app versions choose once; the other role is added by signing in with it.
		assertThat(api.post("/api/v1/me/role", """
				{"role":"EXPERT"}""", farmerAccess).status()).isEqualTo(409);

		long audited = jdbc.sql("select count(*) from audit_logs where action = 'user.role.assigned' and entity_id = :id")
			.param("id", (String) tokens.json("$.userId"))
			.query(Long.class)
			.single();
		assertThat(audited).isEqualTo(1);
	}

	@Test
	void expertCannotUseFarmerEndpointsAndAdminCannotBeSelfAssigned() {
		Response tokens = login(newMobile(), "device-1");
		String access = tokens.json("$.accessToken");
		assertThat(api.post("/api/v1/me/role", """
				{"role":"ADMIN"}""", access).status()).isEqualTo(403);
		assertThat(api.post("/api/v1/me/role", """
				{"role":"EXPERT"}""", access).status()).isEqualTo(200);
		String expertAccess = api.post("/api/v1/auth/refresh", """
				{"refreshToken":"%s"}""".formatted((String) tokens.json("$.refreshToken"))).json("$.accessToken");
		assertThat(api.put("/api/v1/me/farmer-profile", """
				{"name":"A","state":"B","district":"C","taluka":"D","village":"E"}""", expertAccess).status())
			.isEqualTo(403);
	}

	@Test
	void wrongCodeIsLimitedToFiveAttempts() {
		String mobile = newMobile();
		api.post("/api/v1/auth/otp/request", """
				{"mobile":"%s","deviceId":"d"}""".formatted(mobile));
		String correct = SENT.get("+91" + mobile);
		String wrong = correct.equals("000000") ? "000001" : "000000";
		for (int i = 0; i < 5; i++) {
			Response r = api.post("/api/v1/auth/otp/verify", """
					{"mobile":"%s","code":"%s","deviceId":"d"}""".formatted(mobile, wrong));
			assertThat(r.status()).isEqualTo(400);
			assertThat((String) r.json("$.code")).isEqualTo("OTP_INVALID");
			assertThat((Integer) r.json("$.attemptsLeft")).isEqualTo(4 - i);
		}
		Response blocked = api.post("/api/v1/auth/otp/verify", """
				{"mobile":"%s","code":"%s","deviceId":"d"}""".formatted(mobile, correct));
		assertThat(blocked.status()).isEqualTo(429);
		assertThat((String) blocked.json("$.code")).isEqualTo("OTP_TOO_MANY_ATTEMPTS");
	}

	@Test
	void resendIsBlockedFor30Seconds() {
		String mobile = newMobile();
		assertThat(api.post("/api/v1/auth/otp/request", """
				{"mobile":"%s","deviceId":"d"}""".formatted(mobile)).status()).isEqualTo(202);
		Response again = api.post("/api/v1/auth/otp/request", """
				{"mobile":"%s","deviceId":"d"}""".formatted(mobile));
		assertThat(again.status()).isEqualTo(429);
		assertThat((String) again.json("$.code")).isEqualTo("OTP_RESEND_TOO_SOON");
	}

	@Test
	void invalidMobileIsRejected() {
		Response r = api.post("/api/v1/auth/otp/request", """
				{"mobile":"12345","deviceId":"d"}""");
		assertThat(r.status()).isEqualTo(400);
		assertThat((String) r.json("$.code")).isEqualTo("MOBILE_INVALID");
	}

	@Test
	void fixedCodeNumberLogsInWithoutSms() {
		api.post("/api/v1/auth/otp/request", """
				{"mobile":"9999900001","deviceId":"review"}""");
		assertThat(SENT).doesNotContainKey("+919999900001");
		Response r = api.post("/api/v1/auth/otp/verify", """
				{"mobile":"9999900001","code":"111111","deviceId":"review"}""");
		assertThat(r.status()).as(r.toString()).isEqualTo(200);
	}

	@Test
	void reusedRefreshTokenOutsideGraceRevokesSession() {
		Response tokens = login(newMobile(), "device-1");
		String first = tokens.json("$.refreshToken");
		String second = api.post("/api/v1/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(first)).json("$.refreshToken");

		// Pretend the rotation happened long ago, then replay the old token.
		jdbc.sql("update user_sessions set last_used_at = now() - interval '10 minutes' where id = :id")
			.param("id", UUID.fromString(sessionIdOf(tokens)))
			.update();
		Response replay = api.post("/api/v1/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(first));
		assertThat(replay.status()).isEqualTo(401);

		// The legitimate current token is now dead too.
		assertThat(api.post("/api/v1/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(second)).status()).isEqualTo(401);
	}

	@Test
	void retryWithinGraceWindowStillWorks() {
		Response tokens = login(newMobile(), "device-1");
		String first = tokens.json("$.refreshToken");
		assertThat(api.post("/api/v1/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(first)).status()).isEqualTo(200);
		// Response was lost on a poor network; the app retries with the same token.
		assertThat(api.post("/api/v1/auth/refresh", """
				{"refreshToken":"%s"}""".formatted(first)).status()).isEqualTo(200);
	}

	@Test
	void logoutAllDevicesRevokesEverySession() {
		String mobile = newMobile();
		Response phone = login(mobile, "phone");
		jdbc.sql("delete from otp_challenges where mobile = :m").param("m", "+91" + mobile).update();
		Response tablet = login(mobile, "tablet");
		assertThat(tablet.status()).as(tablet.toString()).isEqualTo(200);

		assertThat(api.post("/api/v1/auth/logout", """
				{"allDevices":true}""", (String) phone.json("$.accessToken")).status()).isEqualTo(204);

		for (Response r : new Response[] { phone, tablet }) {
			assertThat(api.post("/api/v1/auth/refresh", """
					{"refreshToken":"%s"}""".formatted((String) r.json("$.refreshToken"))).status()).isEqualTo(401);
		}
	}

	@Test
	void protectedEndpointsNeedAToken() {
		assertThat(api.get("/api/v1/me", null).status()).isEqualTo(401);
		assertThat(api.get("/api/v1/me", "not-a-jwt").status()).isEqualTo(401);
	}

	private String sessionIdOf(Response tokens) {
		String payload = ((String) tokens.json("$.accessToken")).split("\\.")[1];
		String json = new String(java.util.Base64.getUrlDecoder().decode(payload));
		return com.jayway.jsonpath.JsonPath.read(json, "$.sid");
	}
}
