package com.agrixpert.media.internal;

import com.agrixpert.media.MediaPurpose;
import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "media_objects")
class MediaEntity extends BaseEntity {

	enum Status {
		PENDING, ATTACHED
	}

	@Column(name = "owner_user_id", nullable = false, updatable = false)
	private UUID ownerUserId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private MediaPurpose purpose;

	@Column(name = "object_key", nullable = false, updatable = false)
	private String objectKey;

	@Column(name = "content_type", nullable = false)
	private String contentType;

	@Column(name = "size_bytes")
	private Long sizeBytes;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Status status = Status.PENDING;

	@Column(name = "attached_at")
	private Instant attachedAt;

	protected MediaEntity() {
	}

	MediaEntity(UUID ownerUserId, MediaPurpose purpose, String declaredContentType, String extension) {
		this.ownerUserId = ownerUserId;
		this.purpose = purpose;
		this.contentType = declaredContentType;
		this.objectKey = "%s/%s/%s.%s".formatted(purpose.name().toLowerCase().replace('_', '-'), ownerUserId, getId(),
				extension);
	}

	UUID getOwnerUserId() {
		return ownerUserId;
	}

	MediaPurpose getPurpose() {
		return purpose;
	}

	String getObjectKey() {
		return objectKey;
	}

	String getContentType() {
		return contentType;
	}

	Long getSizeBytes() {
		return sizeBytes;
	}

	Status getStatus() {
		return status;
	}

	void markAttached(String detectedType, long size, Instant now) {
		this.contentType = detectedType;
		this.sizeBytes = size;
		this.status = Status.ATTACHED;
		this.attachedAt = now;
	}
}
