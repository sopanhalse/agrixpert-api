package com.agrixpert.farms.internal;

import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "soil_reports")
class SoilReportEntity extends BaseEntity {

	@Column(name = "farm_id", nullable = false, updatable = false)
	private UUID farmId;

	@Column(name = "media_id", nullable = false, updatable = false)
	private UUID mediaId;

	@Column(name = "report_date", nullable = false)
	private LocalDate reportDate;

	private String notes;

	protected SoilReportEntity() {
	}

	SoilReportEntity(UUID farmId, UUID mediaId, LocalDate reportDate, String notes) {
		this.farmId = farmId;
		this.mediaId = mediaId;
		this.reportDate = reportDate;
		this.notes = notes;
	}

	UUID getMediaId() {
		return mediaId;
	}

	LocalDate getReportDate() {
		return reportDate;
	}

	String getNotes() {
		return notes;
	}
}
