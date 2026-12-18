package com.agrixpert.users.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.agrixpert.support.Api;
import com.agrixpert.support.IntegrationTest;
import com.agrixpert.users.ConsentType;
import com.agrixpert.users.Consents;
import com.agrixpert.users.UserAccount;
import com.agrixpert.users.UserAccounts;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.context.WebApplicationContext;

@IntegrationTest
class ConsentsTest {

	@Autowired
	WebApplicationContext context;

	@Autowired
	UserAccounts userAccounts;

	@Autowired
	Consents consents;

	@Autowired
	JwtEncoder jwtEncoder;

	@Autowired
	JdbcClient jdbc;

	@Test
	void latestConsentWinsAndHistoryIsKept() {
		UserAccount user = userAccounts.findOrCreateByMobile("+91" + (7000000000L + (long) (Math.random() * 1e9)), "en");
		String token = tokenFor(user.id());
		Api api = new Api(context);

		assertThat(api.post("/api/v1/consents", """
				{"type":"DATA_SHARING_WITH_EXPERTS","granted":true,"policyVersion":"2026-11"}""", token).status())
			.isEqualTo(201);
		assertThat(consents.isGranted(user.id(), ConsentType.DATA_SHARING_WITH_EXPERTS)).isTrue();

		api.post("/api/v1/consents", """
				{"type":"DATA_SHARING_WITH_EXPERTS","granted":false,"policyVersion":"2026-11"}""", token);
		assertThat(consents.isGranted(user.id(), ConsentType.DATA_SHARING_WITH_EXPERTS)).isFalse();

		List<Boolean> current = api.get("/api/v1/consents", token).json("$[*].granted");
		assertThat(current).containsExactly(false);
		long history = jdbc.sql("select count(*) from consents where user_id = :id").param("id", user.id())
			.query(Long.class).single();
		assertThat(history).isEqualTo(2);
	}

	@Test
	void consentAndAuditRowsCannotBeModified() {
		UserAccount user = userAccounts.findOrCreateByMobile("+91" + (7000000000L + (long) (Math.random() * 1e9)), "en");
		jdbc.sql("""
				insert into consents (id, user_id, type, granted, policy_version, recorded_at, created_at, updated_at)
				values (gen_random_uuid(), :u, 'CAMERA', false, 'v1', now(), now(), now())""")
			.param("u", user.id()).update();
		jdbc.sql("""
				insert into audit_logs (id, action, entity_type, occurred_at, created_at, updated_at)
				values (gen_random_uuid(), 'test', 'test', now(), now(), now())""").update();

		assertThatThrownBy(() -> jdbc.sql("update consents set granted = true").update())
			.hasMessageContaining("append-only");
		assertThatThrownBy(() -> jdbc.sql("delete from audit_logs").update()).hasMessageContaining("append-only");
	}

	private String tokenFor(UUID userId) {
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder().issuer("agrixpert").subject(userId.toString()).issuedAt(now)
			.expiresAt(now.plusSeconds(300)).claim("sid", UUID.randomUUID().toString()).build();
		return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
			.getTokenValue();
	}
}
