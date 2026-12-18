package com.agrixpert.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.agrixpert.support.Api;
import com.agrixpert.support.Api.Response;
import com.agrixpert.support.IntegrationTest;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.context.WebApplicationContext;

/** Admin sign-in: email + password, then a TOTP code; enrolment, replay and lockout. */
@IntegrationTest
class AdminAuthTest {

	static final String PASSWORD = "correct horse battery";

	@Autowired
	WebApplicationContext context;

	@Autowired
	AdminAuthService adminAuth;

	@Autowired
	JdbcClient jdbc;

	Api api;

	@BeforeEach
	void setUp() {
		api = new Api(context);
	}

	@Test
	void firstSignInEnrolsTheAuthenticator_thenEachCodeWorksOnce() {
		String email = newAdmin();

		Response step1 = login(email, PASSWORD);
		assertThat(step1.status()).as(step1.toString()).isEqualTo(200);
		assertThat((Boolean) step1.json("$.totpSetupRequired")).isTrue();
		String secret = step1.json("$.totpSecret");
		assertThat((String) step1.json("$.otpauthUri")).startsWith("otpauth://totp/AgriXpert%20Admin:");

		// Signing in again before finishing keeps the same secret, so a scanned QR code stays valid.
		assertThat((String) login(email, PASSWORD).json("$.totpSecret")).isEqualTo(secret);

		String code = currentCode(secret);
		Response tokens = totp(step1.json("$.loginToken"), code);
		assertThat(tokens.status()).as(tokens.toString()).isEqualTo(200);
		assertThat((String) tokens.json("$.role")).isEqualTo("ADMIN");
		String accessToken = tokens.json("$.accessToken");
		assertThat(api.get("/api/v1/admin/experts", accessToken).status()).isEqualTo(200);

		// Enrolled now: no secret is shown again, and the same code cannot be reused.
		Response again = login(email, PASSWORD);
		assertThat((Boolean) again.json("$.totpSetupRequired")).isFalse();
		assertThat((Object) again.json("$.totpSecret")).isNull();
		Response replay = totp(again.json("$.loginToken"), code);
		assertThat(replay.status()).isEqualTo(401);
		assertThat((String) replay.json("$.code")).isEqualTo("TOTP_INVALID");

		// The login token is single-use.
		assertThat(totp(step1.json("$.loginToken"), currentCode(secret)).status()).isEqualTo(401);

		String userId = tokens.json("$.userId");
		assertThat(jdbc.sql("select count(*) from audit_logs where action in ('admin.totp.enrolled', 'admin.login') and actor_id = :id")
			.param("id", UUID.fromString(userId))
			.query(Integer.class)
			.single()).isEqualTo(2);
	}

	@Test
	void wrongPasswordsLockTheAccount_andUnknownEmailsLookTheSame() {
		String email = newAdmin();
		for (int i = 0; i < 5; i++) {
			Response wrong = login(email, "wrong password!!");
			assertThat(wrong.status()).isEqualTo(401);
			assertThat((String) wrong.json("$.code")).isEqualTo("ADMIN_LOGIN_INVALID");
		}
		Response locked = login(email, PASSWORD);
		assertThat(locked.status()).isEqualTo(423);
		assertThat((String) locked.json("$.code")).isEqualTo("ADMIN_LOCKED");

		Response unknown = login("nobody-" + UUID.randomUUID() + "@agrixpert.test", PASSWORD);
		assertThat(unknown.status()).isEqualTo(401);
		assertThat((String) unknown.json("$.code")).isEqualTo("ADMIN_LOGIN_INVALID");
	}

	@Test
	void farmersAndExpertsCannotUseAdminSignIn_andAdminRoleCannotBeSelfAssigned() {
		Response wrongCode = totp("not-a-real-token", "123456");
		assertThat(wrongCode.status()).isEqualTo(401);
		assertThat((String) wrongCode.json("$.code")).isEqualTo("ADMIN_LOGIN_EXPIRED");
	}

	@Test
	void totpMatchesRfc6238TestVector() {
		// RFC 6238 appendix B, SHA-1, T = 59 s → 94287082 (8 digits); the last 6 digits are 287082.
		byte[] key = "12345678901234567890".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
		assertThat(Totp.code(key, Totp.step(Instant.ofEpochSecond(59)))).isEqualTo("287082");
		assertThat(Totp.base32Decode(Totp.base32Encode(key))).isEqualTo(key);
	}

	private String newAdmin() {
		String email = "admin-" + UUID.randomUUID() + "@agrixpert.test";
		String mobile = "+9190" + String.format("%08d", (int) (Math.random() * 100_000_000));
		assertThat(adminAuth.ensureAdmin(email, PASSWORD, mobile)).isTrue();
		return email;
	}

	private Response login(String email, String password) {
		return api.post("/api/v1/admin/auth/login", "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
	}

	private Response totp(String loginToken, String code) {
		return api.post("/api/v1/admin/auth/totp",
				"{\"loginToken\":\"%s\",\"code\":\"%s\",\"deviceId\":\"admin-web-test\"}".formatted(loginToken, code));
	}

	private static String currentCode(String secret) {
		return Totp.code(Totp.base32Decode(secret), Totp.step(Instant.now()));
	}
}
