package com.agrixpert.auth.internal;

import com.agrixpert.audit.AuditEntry;
import com.agrixpert.audit.AuditLog;
import com.agrixpert.shared.web.ApiException;
import com.agrixpert.users.Role;
import com.agrixpert.users.UserAccount;
import com.agrixpert.users.UserAccounts;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.OptionalLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin sign-in in two steps (spec 3.15): email + password returns a short-lived login token; the
 * login token + a TOTP code from an authenticator app returns the usual access and refresh tokens.
 * On first sign-in the admin is given a new TOTP secret to add to their app, and it is confirmed by
 * the first correct code.
 */
@Service
class AdminAuthService {

	private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);
	static final int MIN_PASSWORD_LENGTH = 12;
	static final String TOTP_ISSUER = "AgriXpert Admin";
	/** Compared against when the email is unknown, so response time does not reveal valid emails. */
	private static final String DUMMY_HASH = new BCryptPasswordEncoder().encode("not-a-real-password");

	private final AdminCredentialRepository credentials;
	private final AdminLoginChallengeRepository challenges;
	private final UserAccounts userAccounts;
	private final SessionService sessions;
	private final SecretBox secretBox;
	private final AdminProperties props;
	private final AuditLog auditLog;
	private final Clock clock;
	private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);

	AdminAuthService(AdminCredentialRepository credentials, AdminLoginChallengeRepository challenges,
			UserAccounts userAccounts, SessionService sessions, SecretBox secretBox, AdminProperties props,
			AuditLog auditLog, Clock clock, Environment environment) {
		checkTotpSetting(props.totpRequired(), environment);
		this.credentials = credentials;
		this.challenges = challenges;
		this.userAccounts = userAccounts;
		this.sessions = sessions;
		this.secretBox = secretBox;
		this.props = props;
		this.auditLog = auditLog;
		this.clock = clock;
	}

	/** Step 1. Failures are committed (noRollbackFor) so the lockout counter survives the error. */
	@Transactional(noRollbackFor = ApiException.class)
	AdminLoginResponse login(AdminLoginRequest request) {
		Instant now = Instant.now(clock);
		String email = normalize(request.email());
		AdminCredentialEntity credential = credentials.findWithLockByEmail(email).orElse(null);
		if (credential == null) {
			passwords.matches(request.password(), DUMMY_HASH);
			throw invalidLogin();
		}
		if (credential.isLocked(now)) {
			throw locked();
		}
		if (!passwords.matches(request.password(), credential.getPasswordHash())) {
			failed(credential, now, "password");
			throw invalidLogin();
		}
		UserAccount user = userAccounts.findById(credential.getUserId()).orElseThrow(AdminAuthService::invalidLogin);
		if (!user.isActive() || user.role() != Role.ADMIN) {
			throw ApiException.forbidden("ACCOUNT_SUSPENDED", "This account is not active");
		}

		if (!props.totpRequired()) {
			credential.recordPasswordOnlyLogin(now);
			auditLog.record(AuditEntry.of(user.id(), Role.ADMIN.name(), "admin.login", "user", user.id())
				.withReason("Authenticator check switched off (local development)"));
			String device = request.deviceId() == null || request.deviceId().isBlank() ? "admin-web" : request.deviceId();
			return new AdminLoginResponse(null, null, false, null, null, sessions.start(user, device, "Admin portal", null));
		}

		String loginToken = Hashing.randomToken();
		Instant expiresAt = now.plus(props.challengeTtl());
		challenges.save(new AdminLoginChallengeEntity(credential.getUserId(), Hashing.sha256Hex(loginToken), expiresAt));

		if (credential.isTotpConfirmed()) {
			return new AdminLoginResponse(loginToken, expiresAt, false, null, null, null);
		}
		// Not enrolled yet. Keep a pending secret across sign-in attempts, so a QR code the admin already
		// scanned stays valid; it is confirmed by the first correct code.
		String secret;
		if (credential.getTotpSecretEnc() != null) {
			secret = secretBox.decrypt(credential.getTotpSecretEnc());
		}
		else {
			secret = Totp.newSecret();
			credential.setPendingTotpSecret(secretBox.encrypt(secret));
		}
		return new AdminLoginResponse(loginToken, expiresAt, true, secret,
				Totp.otpauthUri(TOTP_ISSUER, credential.getEmail(), secret), null);
	}

	/** Step 2. */
	@Transactional(noRollbackFor = ApiException.class)
	TokenResponse verifyTotp(AdminTotpRequest request) {
		Instant now = Instant.now(clock);
		AdminLoginChallengeEntity challenge = challenges.findWithLockByTokenHash(Hashing.sha256Hex(request.loginToken()))
			.filter(c -> c.isUsable(now, props.maxFailedAttempts()))
			.orElseThrow(() -> ApiException.unauthorized("ADMIN_LOGIN_EXPIRED", "Sign in again"));
		AdminCredentialEntity credential = credentials.findWithLockByUserId(challenge.getUserId())
			.orElseThrow(() -> ApiException.unauthorized("ADMIN_LOGIN_EXPIRED", "Sign in again"));
		if (credential.isLocked(now)) {
			throw locked();
		}
		if (credential.getTotpSecretEnc() == null) {
			throw ApiException.unauthorized("ADMIN_LOGIN_EXPIRED", "Sign in again");
		}

		String secret = secretBox.decrypt(credential.getTotpSecretEnc());
		OptionalLong step = Totp.verify(secret, request.code(), now);
		boolean replay = step.isPresent() && credential.getLastTotpStep() != null
				&& step.getAsLong() <= credential.getLastTotpStep();
		if (step.isEmpty() || replay) {
			challenge.recordAttempt();
			failed(credential, now, "totp");
			throw new ApiException(HttpStatus.UNAUTHORIZED, "TOTP_INVALID", "Incorrect authenticator code",
					java.util.Map.of("attemptsLeft", Math.max(0, props.maxFailedAttempts() - challenge.getAttempts())));
		}

		boolean firstEnrolment = !credential.isTotpConfirmed();
		credential.recordLogin(step.getAsLong(), now);
		challenge.consume(now);
		UserAccount user = userAccounts.findById(credential.getUserId()).orElseThrow();
		if (firstEnrolment) {
			auditLog.record(AuditEntry.of(user.id(), Role.ADMIN.name(), "admin.totp.enrolled", "user", user.id()));
		}
		auditLog.record(AuditEntry.of(user.id(), Role.ADMIN.name(), "admin.login", "user", user.id()));
		return sessions.start(user, request.deviceId(), "Admin portal", null);
	}

	/**
	 * The authenticator step is mandatory (spec 3.15). Switching it off is allowed only with the
	 * "local" profile, so a wrong environment variable cannot weaken staging or production.
	 */
	static void checkTotpSetting(boolean totpRequired, Environment environment) {
		if (totpRequired) {
			return;
		}
		if (!environment.acceptsProfiles(Profiles.of("local"))) {
			throw new IllegalStateException(
					"agrixpert.admin.totp-required=false is only allowed with the 'local' profile");
		}
		log.warn("Admin authenticator check is SWITCHED OFF (local profile). Never use this outside development.");
	}

	/** Creates the admin credential for the bootstrap account if missing. Returns true if created. */
	@Transactional
	boolean ensureAdmin(String email, String password, String e164Mobile) {
		String normalized = normalize(email);
		if (credentials.existsByEmail(normalized)) {
			return false;
		}
		if (password.length() < MIN_PASSWORD_LENGTH) {
			throw new IllegalStateException("Admin password must be at least " + MIN_PASSWORD_LENGTH + " characters");
		}
		UserAccount admin = userAccounts.createAdmin(e164Mobile);
		credentials.save(new AdminCredentialEntity(admin.id(), normalized, passwords.encode(password)));
		auditLog.record(AuditEntry.of(null, null, "admin.credential.created", "user", admin.id())
			.withChange(java.util.Map.of(), java.util.Map.of("email", normalized)));
		return true;
	}

	private void failed(AdminCredentialEntity credential, Instant now, String step) {
		boolean lockedNow = credential.recordFailure(props.maxFailedAttempts(), props.lockout(), now);
		if (lockedNow) {
			auditLog.record(AuditEntry.of(credential.getUserId(), Role.ADMIN.name(), "admin.login.locked", "user",
					credential.getUserId()).withReason("Too many wrong " + step + " attempts"));
		}
	}

	private static String normalize(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

	private static ApiException invalidLogin() {
		return ApiException.unauthorized("ADMIN_LOGIN_INVALID", "Wrong email or password");
	}

	private static ApiException locked() {
		return new ApiException(HttpStatus.LOCKED, "ADMIN_LOCKED", "Too many failed attempts. Try again later");
	}
}
