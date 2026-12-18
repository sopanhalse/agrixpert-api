package com.agrixpert.crops.internal;

import com.agrixpert.crops.CropStage;
import com.agrixpert.farms.AreaUnit;
import com.agrixpert.farms.IrrigationType;
import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "crop_cycles")
class CropCycleEntity extends BaseEntity {

	enum Status {
		ACTIVE, CLOSED
	}

	@Column(name = "farm_id", nullable = false, updatable = false)
	private UUID farmId;

	@Column(name = "crop_id", nullable = false)
	private UUID cropId;

	private String variety;

	@Column(nullable = false)
	private BigDecimal area;

	@Enumerated(EnumType.STRING)
	@Column(name = "area_unit", nullable = false)
	private AreaUnit areaUnit;

	@Column(name = "sowing_date", nullable = false)
	private LocalDate sowingDate;

	@Column(name = "expected_harvest_date")
	private LocalDate expectedHarvestDate;

	@Column(name = "seed_source")
	private String seedSource;

	@Enumerated(EnumType.STRING)
	@Column(name = "irrigation_method")
	private IrrigationType irrigationMethod;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private CropStage stage;

	@Column(name = "previous_crop")
	private String previousCrop;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Status status = Status.ACTIVE;

	@Column(name = "closed_at")
	private Instant closedAt;

	@Column(name = "yield_quantity")
	private BigDecimal yieldQuantity;

	@Column(name = "yield_unit")
	private String yieldUnit;

	@Column(name = "cost_inr")
	private BigDecimal costInr;

	@Column(name = "revenue_inr")
	private BigDecimal revenueInr;

	protected CropCycleEntity() {
	}

	CropCycleEntity(UUID id, UUID farmId) {
		super(id);
		this.farmId = farmId;
	}

	void apply(CycleRequest r) {
		this.cropId = r.cropId();
		this.variety = trim(r.variety());
		this.area = r.area();
		this.areaUnit = r.areaUnit();
		this.sowingDate = r.sowingDate();
		this.expectedHarvestDate = r.expectedHarvestDate();
		this.seedSource = trim(r.seedSource());
		this.irrigationMethod = r.irrigationMethod();
		this.stage = r.stage();
		this.previousCrop = trim(r.previousCrop());
	}

	void close(CloseCycleRequest r, Instant now) {
		this.status = Status.CLOSED;
		this.closedAt = now;
		this.stage = CropStage.HARVESTED;
		this.yieldQuantity = r.yieldQuantity();
		this.yieldUnit = r.yieldUnit() == null ? null : r.yieldUnit().name();
		this.costInr = r.costInr();
		this.revenueInr = r.revenueInr();
	}

	UUID getFarmId() {
		return farmId;
	}

	UUID getCropId() {
		return cropId;
	}

	LocalDate getSowingDate() {
		return sowingDate;
	}

	boolean isActive() {
		return status == Status.ACTIVE;
	}

	CycleResponse toResponse(CropResponse crop) {
		return new CycleResponse(getId(), farmId, crop, variety, area, areaUnit, sowingDate, expectedHarvestDate,
				seedSource, irrigationMethod, stage, previousCrop, status.name(), closedAt, yieldQuantity,
				yieldUnit == null ? null : YieldUnit.valueOf(yieldUnit), costInr, revenueInr, getCreatedAt());
	}

	private static String trim(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}
}
