package com.agrixpert.auth.internal;

import com.agrixpert.shared.persistence.BaseEntity;
import com.agrixpert.users.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One per signed-in device. Only SHA-256 hashes of refresh tokens are stored. */
@Entity
@Table(name = "user_sessions")
class SessionEntity extends BaseEntity {

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(name = "device_id", nullable = false)
	private String deviceId;

	@Column(name = "device_name")
	private String deviceName;

	/** FARMER or EXPERT, chosen at sign-in; null when the account's own role applies. */
	@Enumerated(EnumType.STRING)
	private Role role;

	@Column(name = "refresh_hash", nullable = false, unique = true)
	private String refreshHash;

	@Column(name = "previous_refresh_hash")
	private String previousRefreshHash;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "last_used_at")
	private Instant lastUsedAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	protected SessionEntity() {
	}

	SessionEntity(UUID userId, String deviceId, String deviceName, Role role, String refreshHash,
			Instant expiresAt) {
		this.userId = userId;
		this.deviceId = deviceId;
		this.deviceName = deviceName;
		this.role = role;
		this.refreshHash = refreshHash;
		this.expiresAt = expiresAt;
	}

	UUID getUserId() {
		return userId;
	}

	Role getRole() {
		return role;
	}

	Instant getExpiresAt() {
		return expiresAt;
	}

	Instant getLastUsedAt() {
		return lastUsedAt;
	}

	boolean isUsable(Instant now) {
		return revokedAt == null && now.isBefore(expiresAt);
	}

	boolean isRevoked() {
		return revokedAt != null;
	}

	void rotate(String newHash, Instant now) {
		previousRefreshHash = refreshHash;
		refreshHash = newHash;
		lastUsedAt = now;
	}

	void revoke(Instant now) {
		if (revokedAt == null) {
			revokedAt = now;
		}
	}
}
