package com.agrixpert.auth.internal;

import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface AdminCredentialRepository extends JpaRepository<AdminCredentialEntity, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<AdminCredentialEntity> findWithLockByEmail(String email);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<AdminCredentialEntity> findWithLockByUserId(UUID userId);

	boolean existsByEmail(String email);
}

interface AdminLoginChallengeRepository extends JpaRepository<AdminLoginChallengeEntity, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<AdminLoginChallengeEntity> findWithLockByTokenHash(String tokenHash);
}

@Entity
@Table(name = "admin_credentials")
class AdminCredentialEntity extends BaseEntity {

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(nullable = false)
	private String email;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Column(name = "totp_secret_enc")
	private String totpSecretEnc;

	@Column(name = "totp_confirmed_at")
	private Instant totpConfirmedAt;

	@Column(name = "last_totp_step")
	private Long lastTotpStep;

	@Column(name = "failed_attempts", nullable = false)
	private int failedAttempts;

	@Column(name = "locked_until")
	private Instant lockedUntil;

	@Column(name = "last_login_at")
	private Instant lastLoginAt;

	protected AdminCredentialEntity() {
	}

	AdminCredentialEntity(UUID userId, String email, String passwordHash) {
		this.userId = userId;
		this.email = email;
		this.passwordHash = passwordHash;
	}

	UUID getUserId() {
		return userId;
	}

	String getEmail() {
		return email;
	}

	String getPasswordHash() {
		return passwordHash;
	}

	String getTotpSecretEnc() {
		return totpSecretEnc;
	}

	boolean isTotpConfirmed() {
		return totpConfirmedAt != null;
	}

	Long getLastTotpStep() {
		return lastTotpStep;
	}

	boolean isLocked(Instant now) {
		return lockedUntil != null && lockedUntil.isAfter(now);
	}

	void setPendingTotpSecret(String encrypted) {
		this.totpSecretEnc = encrypted;
	}

	/** Counts a wrong password or TOTP code; locks the account after {@code max} in a row. */
	boolean recordFailure(int max, Duration lockout, Instant now) {
		failedAttempts++;
		if (failedAttempts >= max) {
			lockedUntil = now.plus(lockout);
			failedAttempts = 0;
			return true;
		}
		return false;
	}

	/** Sign-in with the authenticator check switched off (local development only). */
	void recordPasswordOnlyLogin(Instant now) {
		failedAttempts = 0;
		lockedUntil = null;
		lastLoginAt = now;
	}

	void recordLogin(long totpStep, Instant now) {
		if (totpConfirmedAt == null) {
			totpConfirmedAt = now;
		}
		lastTotpStep = totpStep;
		failedAttempts = 0;
		lockedUntil = null;
		lastLoginAt = now;
	}
}

@Entity
@Table(name = "admin_login_challenges")
class AdminLoginChallengeEntity extends BaseEntity {

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(name = "token_hash", nullable = false, updatable = false)
	private String tokenHash;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "consumed_at")
	private Instant consumedAt;

	protected AdminLoginChallengeEntity() {
	}

	AdminLoginChallengeEntity(UUID userId, String tokenHash, Instant expiresAt) {
		this.userId = userId;
		this.tokenHash = tokenHash;
		this.expiresAt = expiresAt;
	}

	UUID getUserId() {
		return userId;
	}

	int getAttempts() {
		return attempts;
	}

	boolean isUsable(Instant now, int maxAttempts) {
		return consumedAt == null && expiresAt.isAfter(now) && attempts < maxAttempts;
	}

	void recordAttempt() {
		attempts++;
	}

	void consume(Instant now) {
		consumedAt = now;
	}
}
