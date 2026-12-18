package com.agrixpert.users.internal;

import com.agrixpert.shared.persistence.BaseEntity;
import com.agrixpert.users.ConsentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Append-only; a database trigger rejects updates and deletes. */
@Entity
@Table(name = "consents")
class ConsentEntity extends BaseEntity {

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private ConsentType type;

	@Column(nullable = false, updatable = false)
	private boolean granted;

	@Column(name = "policy_version", nullable = false, updatable = false)
	private String policyVersion;

	@Column(name = "recorded_at", nullable = false, updatable = false)
	private Instant recordedAt;

	protected ConsentEntity() {
	}

	ConsentEntity(UUID userId, ConsentType type, boolean granted, String policyVersion, Instant recordedAt) {
		this.userId = userId;
		this.type = type;
		this.granted = granted;
		this.policyVersion = policyVersion;
		this.recordedAt = recordedAt;
	}

	ConsentType getType() {
		return type;
	}

	boolean isGranted() {
		return granted;
	}

	ConsentResponse toResponse() {
		return new ConsentResponse(type, granted, policyVersion, recordedAt);
	}
}
