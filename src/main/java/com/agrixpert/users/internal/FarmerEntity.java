package com.agrixpert.users.internal;

import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "farmers")
class FarmerEntity extends BaseEntity {

	@Column(name = "user_id", nullable = false, unique = true)
	private UUID userId;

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

	private String email;

	@Column(name = "experience_years")
	private Integer experienceYears;

	protected FarmerEntity() {
	}

	FarmerEntity(UUID userId) {
		this.userId = userId;
	}

	void update(FarmerProfileRequest r) {
		this.name = r.name().strip();
		this.state = r.state().strip();
		this.district = r.district().strip();
		this.taluka = r.taluka().strip();
		this.village = r.village().strip();
		this.email = r.email() == null || r.email().isBlank() ? null : r.email().strip();
		this.experienceYears = r.experienceYears();
	}

	FarmerProfileResponse toResponse() {
		return new FarmerProfileResponse(name, state, district, taluka, village, email, experienceYears);
	}
}
