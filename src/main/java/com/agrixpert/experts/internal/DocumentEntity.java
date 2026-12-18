package com.agrixpert.experts.internal;

import com.agrixpert.experts.DocumentType;
import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface ExpertRepository extends JpaRepository<ExpertEntity, UUID> {

	Optional<ExpertEntity> findByUserId(UUID userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<ExpertEntity> findWithLockByUserId(UUID userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<ExpertEntity> findWithLockById(UUID id);
}

interface DocumentRepository extends JpaRepository<DocumentEntity, UUID> {

	List<DocumentEntity> findByExpertIdAndRemovedAtIsNullOrderByCreatedAt(UUID expertId);
}

enum DocumentStatus {
	/** Uploaded by the expert, not yet confirmed by an admin. */
	UPLOADED,
	/** An admin checked this document when approving the expert. */
	CHECKED
}

@Entity
@Table(name = "expert_documents")
class DocumentEntity extends BaseEntity {

	@Column(name = "expert_id", nullable = false, updatable = false)
	private UUID expertId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private DocumentType type;

	@Column(name = "media_id", nullable = false, updatable = false)
	private UUID mediaId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private DocumentStatus status = DocumentStatus.UPLOADED;

	@Column(name = "reviewed_by")
	private UUID reviewedBy;

	@Column(name = "reviewed_at")
	private Instant reviewedAt;

	@Column(name = "removed_at")
	private Instant removedAt;

	protected DocumentEntity() {
	}

	DocumentEntity(UUID expertId, DocumentType type, UUID mediaId) {
		this.expertId = expertId;
		this.type = type;
		this.mediaId = mediaId;
	}

	UUID getExpertId() {
		return expertId;
	}

	DocumentType getType() {
		return type;
	}

	UUID getMediaId() {
		return mediaId;
	}

	DocumentStatus getStatus() {
		return status;
	}

	Instant getReviewedAt() {
		return reviewedAt;
	}

	boolean isRemoved() {
		return removedAt != null;
	}

	void markChecked(UUID adminId, Instant now) {
		this.status = DocumentStatus.CHECKED;
		this.reviewedBy = adminId;
		this.reviewedAt = now;
	}

	/** Soft delete: the file and the row stay, so past admin decisions can still be traced. */
	void remove(Instant now) {
		this.removedAt = now;
	}
}
