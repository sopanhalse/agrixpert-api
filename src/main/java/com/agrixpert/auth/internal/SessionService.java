package com.agrixpert.auth.internal;

import com.agrixpert.audit.AuditEntry;
import com.agrixpert.audit.AuditLog;
import com.agrixpert.shared.security.CurrentUser;
import com.agrixpert.shared.security.JwtProperties;
import com.agrixpert.shared.web.ApiException;
import com.agrixpert.users.Role;
import com.agrixpert.users.UserAccount;
import com.agrixpert.users.UserAccounts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Per-device sessions with rotating refresh tokens. Presenting an already-rotated refresh token
 * revokes the session (token theft), except within a short grace window so a retry after a lost
 * response on a poor network does not log the farmer out.
 */
@Service
class SessionService {

	static final Duration ROTATION_GRACE = Duration.ofSeconds(60);

	private final SessionRepository sessions;
	private final UserAccounts userAccounts;
	private final JwtEncoder jwtEncoder;
	private final JwtProperties jwtProps;
	private final AuditLog auditLog;
	private final Clock clock;

	SessionService(SessionRepository sessions, UserAccounts userAccounts, JwtEncoder jwtEncoder,
			JwtProperties jwtProps, AuditLog auditLog, Clock clock) {
		this.sessions = sessions;
		this.userAccounts = userAccounts;
		this.jwtEncoder = jwtEncoder;
		this.jwtProps = jwtProps;
		this.auditLog = auditLog;
		this.clock = clock;
	}

	/** @param role the role to act in for this session, or null to use the account's own role */
	@Transactional
	TokenResponse start(UserAccount user, String deviceId, String deviceName, Role role) {
		Instant now = Instant.now(clock);
		sessions.findByUserIdAndDeviceIdAndRevokedAtIsNull(user.id(), deviceId).forEach(s -> s.revoke(now));
		String refreshToken = Hashing.randomToken();
		SessionEntity session = sessions.save(new SessionEntity(user.id(), deviceId, deviceName, role,
				Hashing.sha256Hex(refreshToken), now.plus(jwtProps.refreshTokenTtl())));
		return tokens(user, session, refreshToken, now);
	}

	@Transactional(noRollbackFor = ApiException.class)
	TokenResponse refresh(String refreshToken) {
		Instant now = Instant.now(clock);
		String hash = Hashing.sha256Hex(refreshToken);

		Optional<SessionEntity> current = sessions.findByRefreshHash(hash);
		SessionEntity session;
		if (current.isPresent()) {
			session = current.get();
		}
		else {
			session = sessions.findByPreviousRefreshHash(hash).orElseThrow(SessionService::invalid);
			boolean withinGrace = session.getLastUsedAt() != null
					&& Duration.between(session.getLastUsedAt(), now).compareTo(ROTATION_GRACE) <= 0;
			if (!withinGrace) {
				if (!session.isRevoked()) {
					session.revoke(now);
					auditLog.record(AuditEntry.of(session.getUserId(), null, "session.refresh_reuse_detected",
							"user_session", session.getId()));
				}
				throw invalid();
			}
		}
		if (!session.isUsable(now)) {
			throw invalid();
		}
		UserAccount user = userAccounts.findById(session.getUserId()).orElseThrow(SessionService::invalid);
		if (!user.isActive()) {
			session.revoke(now);
			throw ApiException.forbidden("ACCOUNT_SUSPENDED", "This account is not active");
		}
		String newRefresh = Hashing.randomToken();
		session.rotate(Hashing.sha256Hex(newRefresh), now);
		return tokens(user, session, newRefresh, now);
	}

	@Transactional
	void logout(CurrentUser currentUser, boolean allDevices) {
		Instant now = Instant.now(clock);
		if (allDevices) {
			sessions.findByUserIdAndRevokedAtIsNull(currentUser.userId()).forEach(s -> s.revoke(now));
			auditLog.record(AuditEntry.of(currentUser.userId(), currentUser.role().orElse(null),
					"session.logout_all_devices", "user", currentUser.userId()));
		}
		else {
			sessions.findById(currentUser.sessionId())
				.filter(s -> s.getUserId().equals(currentUser.userId()))
				.ifPresent(s -> s.revoke(now));
		}
	}

	private TokenResponse tokens(UserAccount user, SessionEntity session, String refreshToken, Instant now) {
		Instant expiresAt = now.plus(jwtProps.accessTokenTtl());
		JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
			.issuer(jwtProps.issuer())
			.subject(user.id().toString())
			.issuedAt(now)
			.expiresAt(expiresAt)
			.id(UUID.randomUUID().toString())
			.claim(CurrentUser.SESSION_CLAIM, session.getId().toString())
			.claim("lang", user.language());
		Role role = session.getRole() != null ? session.getRole() : user.role();
		if (role != null) {
			claims.claim(CurrentUser.ROLE_CLAIM, role.name());
		}
		String accessToken = jwtEncoder
			.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims.build()))
			.getTokenValue();
		return new TokenResponse(accessToken, jwtProps.accessTokenTtl().toSeconds(), refreshToken,
				session.getExpiresAt(), user.id(), role, user.language());
	}

	private static ApiException invalid() {
		return ApiException.unauthorized("REFRESH_INVALID", "Session expired. Log in again");
	}
}
