package com.agrixpert.auth.internal;

import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "otp_challenges")
class OtpChallengeEntity extends BaseEntity {

	@Column(nullable = false)
	private String mobile;

	@Column(name = "device_id", nullable = false)
	private String deviceId;

	@Column(name = "code_hash", nullable = false)
	private String codeHash;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "consumed_at")
	private Instant consumedAt;

	private String ip;

	protected OtpChallengeEntity() {
	}

	OtpChallengeEntity(String mobile, String deviceId, Instant expiresAt, String ip) {
		this.mobile = mobile;
		this.deviceId = deviceId;
		this.expiresAt = expiresAt;
		this.ip = ip;
	}

	void setCodeHash(String codeHash) {
		this.codeHash = codeHash;
	}

	String getCodeHash() {
		return codeHash;
	}

	boolean isExpired(Instant now) {
		return !now.isBefore(expiresAt);
	}

	boolean isConsumed() {
		return consumedAt != null;
	}

	int getAttempts() {
		return attempts;
	}

	void recordAttempt() {
		attempts++;
	}

	void consume(Instant now) {
		consumedAt = now;
	}
}
