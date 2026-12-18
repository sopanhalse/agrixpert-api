package com.agrixpert.farms.internal;

import com.agrixpert.farms.AreaUnit;
import com.agrixpert.farms.IrrigationType;
import com.agrixpert.farms.SoilType;
import com.agrixpert.farms.Tenure;
import com.agrixpert.farms.WaterSource;
import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "farms")
class FarmEntity extends BaseEntity {

	@Column(name = "owner_user_id", nullable = false, updatable = false)
	private UUID ownerUserId;

	@Column(name = "farm_code", nullable = false, updatable = false)
	private String farmCode;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String state;

	@Column(nullable = false)
	private String district;

	@Column(nullable = false)
	private String taluka;

	@Column(nullable = false)
	private String village;

	private BigDecimal latitude;

	private BigDecimal longitude;

	@Column(nullable = false)
	private BigDecimal area;

	@Enumerated(EnumType.STRING)
	@Column(name = "area_unit", nullable = false)
	private AreaUnit areaUnit;

	@Enumerated(EnumType.STRING)
	@Column(name = "soil_type")
	private SoilType soilType;

	@Enumerated(EnumType.STRING)
	@Column(name = "irrigation_type")
	private IrrigationType irrigationType;

	@Enumerated(EnumType.STRING)
	@Column(name = "water_source")
	private WaterSource waterSource;

	@Enumerated(EnumType.STRING)
	private Tenure tenure;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	protected FarmEntity() {
	}

	FarmEntity(UUID id, UUID ownerUserId, String farmCode) {
		super(id);
		this.ownerUserId = ownerUserId;
		this.farmCode = farmCode;
	}

	void apply(FarmRequest r) {
		this.name = r.name().strip();
		this.state = r.state().strip();
		this.district = r.district().strip();
		this.taluka = r.taluka().strip();
		this.village = r.village().strip();
		this.latitude = r.latitude();
		this.longitude = r.longitude();
		this.area = r.area();
		this.areaUnit = r.areaUnit();
		this.soilType = r.soilType();
		this.irrigationType = r.irrigationType();
		this.waterSource = r.waterSource();
		this.tenure = r.tenure();
	}

	UUID getOwnerUserId() {
		return ownerUserId;
	}

	boolean isArchived() {
		return deletedAt != null;
	}

	void archive(Instant now) {
		deletedAt = now;
	}

	boolean hasCoordinates() {
		return latitude != null && longitude != null;
	}

	FarmResponse toResponse() {
		return new FarmResponse(getId(), farmCode, name, state, district, taluka, village, latitude, longitude, area,
				areaUnit, soilType, irrigationType, waterSource, tenure, getCreatedAt());
	}
}
