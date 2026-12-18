package com.agrixpert.crops.internal;

import com.agrixpert.crops.ActivityType;
import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "crop_activities")
class ActivityEntity extends BaseEntity {

	@Column(name = "cycle_id", nullable = false, updatable = false)
	private UUID cycleId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ActivityType type;

	@Column(name = "activity_date", nullable = false)
	private LocalDate activityDate;

	private String notes;

	@Column(name = "media_id")
	private UUID mediaId;

	@Column(name = "created_by", nullable = false, updatable = false)
	private UUID createdBy;

	protected ActivityEntity() {
	}

	ActivityEntity(UUID id, UUID cycleId, ActivityType type, LocalDate activityDate, String notes, UUID mediaId,
			UUID createdBy) {
		super(id);
		this.cycleId = cycleId;
		this.type = type;
		this.activityDate = activityDate;
		this.notes = notes;
		this.mediaId = mediaId;
		this.createdBy = createdBy;
	}

	UUID getCycleId() {
		return cycleId;
	}

	ActivityType getType() {
		return type;
	}

	LocalDate getActivityDate() {
		return activityDate;
	}

	String getNotes() {
		return notes;
	}

	UUID getMediaId() {
		return mediaId;
	}
}
