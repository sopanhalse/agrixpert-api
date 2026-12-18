package com.agrixpert.shared.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * UUID key assigned in the application, plus created_at/updated_at (spec section 4). Implements
 * Persistable so saving a new entity is a plain INSERT without a preceding SELECT.
 */
@MappedSuperclass
public abstract class BaseEntity implements Persistable<UUID> {

	@Id
	private UUID id = UUID.randomUUID();

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Transient
	private boolean isNew = true;

	protected BaseEntity() {
	}

	/**
	 * Uses an ID chosen by the client when given. Creates that accept a client ID are idempotent:
	 * retrying after a lost response returns the existing record instead of a duplicate.
	 */
	protected BaseEntity(UUID id) {
		if (id != null) {
			this.id = id;
		}
	}

	@Override
	public UUID getId() {
		return id;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	@Override
	public boolean isNew() {
		return isNew;
	}

	@PrePersist
	void onPrePersist() {
		Instant now = Instant.now();
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void onPreUpdate() {
		updatedAt = Instant.now();
	}

	@PostLoad
	@PostPersist
	void markNotNew() {
		isNew = false;
	}
}
