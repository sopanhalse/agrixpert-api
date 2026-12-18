package com.agrixpert.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.agrixpert.support.Api;
import com.agrixpert.support.Api.Response;
import com.agrixpert.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.context.WebApplicationContext;

/** Local development switch: admin sign-in with password only. Refused outside the local profile. */
@IntegrationTest
@ActiveProfiles("local")
@TestPropertySource(properties = "agrixpert.admin.totp-required=false")
class AdminAuthWithoutTotpTest {

	@Autowired
	WebApplicationContext context;

	@Autowired
	AdminAuthService adminAuth;

	@Test
	void passwordAloneSignsInWhenSwitchedOffLocally() {
		String email = "admin-" + UUID.randomUUID() + "@agrixpert.test";
		String mobile = "+9191" + String.format("%08d", (int) (Math.random() * 100_000_000));
		adminAuth.ensureAdmin(email, "correct horse battery", mobile);

		Api api = new Api(context);
		Response login = api.post("/api/v1/admin/auth/login",
				"{\"email\":\"%s\",\"password\":\"correct horse battery\",\"deviceId\":\"admin-web-test\"}".formatted(email));
		assertThat(login.status()).as(login.toString()).isEqualTo(200);
		assertThat((Object) login.json("$.loginToken")).isNull();
		assertThat((String) login.json("$.tokens.role")).isEqualTo("ADMIN");
		assertThat(api.get("/api/v1/admin/experts", (String) login.json("$.tokens.accessToken")).status()).isEqualTo(200);

		// A wrong password is still refused.
		assertThat(api.post("/api/v1/admin/auth/login",
				"{\"email\":\"%s\",\"password\":\"wrong password!!\"}".formatted(email)).status()).isEqualTo(401);
	}

	@Test
	void switchingOffIsRefusedOutsideTheLocalProfile() {
		MockEnvironment staging = new MockEnvironment();
		staging.setActiveProfiles("staging");
		assertThatThrownBy(() -> AdminAuthService.checkTotpSetting(false, staging))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> AdminAuthService.checkTotpSetting(false, new MockEnvironment()))
			.isInstanceOf(IllegalStateException.class);

		MockEnvironment local = new MockEnvironment();
		local.setActiveProfiles("local");
		AdminAuthService.checkTotpSetting(false, local);
		AdminAuthService.checkTotpSetting(true, staging);
	}
}
