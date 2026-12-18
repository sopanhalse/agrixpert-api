package com.agrixpert.support;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Creates users directly in the database and signs access tokens for them, so feature tests do not
 * repeat the OTP flow (covered by AuthFlowTest).
 */
@Component
public class TestUsers {

	private final JdbcClient jdbc;
	private final JwtEncoder jwtEncoder;

	public TestUsers(JdbcClient jdbc, JwtEncoder jwtEncoder) {
		this.jdbc = jdbc;
		this.jwtEncoder = jwtEncoder;
	}

	public User farmer() {
		return create("FARMER");
	}

	public User expert() {
		return create("EXPERT");
	}

	/** An admin with a token, skipping password + TOTP sign-in (covered by AdminAuthTest). */
	public User admin() {
		return create("ADMIN");
	}

	public void grantConsent(User user, String type) {
		jdbc.sql("""
				insert into consents (id, user_id, type, granted, policy_version, recorded_at, created_at, updated_at)
				values (gen_random_uuid(), :u, :t, true, 'test', now(), now(), now())""")
			.param("u", user.id())
			.param("t", type)
			.update();
	}

	private User create(String role) {
		UUID id = UUID.randomUUID();
		String mobile = "+917" + String.format("%09d", ThreadLocalRandom.current().nextInt(1_000_000_000));
		jdbc.sql("""
				insert into users (id, mobile, role, language, status, created_at, updated_at)
				values (:id, :mobile, :role, 'en', 'ACTIVE', now(), now())""")
			.param("id", id)
			.param("mobile", mobile)
			.param("role", role)
			.update();
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer("agrixpert")
			.subject(id.toString())
			.issuedAt(now)
			.expiresAt(now.plusSeconds(900))
			.claim("sid", UUID.randomUUID().toString())
			.claim("role", role)
			.build();
		String token = jwtEncoder
			.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
			.getTokenValue();
		return new User(id, token);
	}

	public record User(UUID id, String token) {
	}
}
