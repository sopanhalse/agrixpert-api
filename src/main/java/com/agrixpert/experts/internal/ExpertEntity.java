package com.agrixpert.experts.internal;

import com.agrixpert.experts.Availability;
import com.agrixpert.experts.VerificationStatus;
import com.agrixpert.shared.persistence.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "experts")
class ExpertEntity extends BaseEntity {

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(nullable = false)
	private String name;

	private String email;

	@Column(name = "photo_media_id")
	private UUID photoMediaId;

	@Column(name = "years_experience", nullable = false)
	private int yearsExperience;

	@Column(nullable = false)
	private String bio;

	private String organization;

	@Column(nullable = false)
	private String state;

	@Column(nullable = false)
	private String district;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(nullable = false, columnDefinition = "varchar(8)[]")
	private List<String> languages = new ArrayList<>();

	@Enumerated(EnumType.STRING)
	@Column(name = "verification_status", nullable = false)
	private VerificationStatus status = VerificationStatus.DRAFT;

	@Column(name = "status_note")
	private String statusNote;

	@Column(name = "submitted_at")
	private Instant submittedAt;

	@Column(name = "verified_at")
	private Instant verifiedAt;

	@Column(name = "average_rating")
	private BigDecimal averageRating;

	@Column(name = "consultation_count", nullable = false)
	private int consultationCount;

	@Column(name = "review_count", nullable = false)
	private int reviewCount;

	@Column(name = "median_response_minutes")
	private Integer medianResponseMinutes;

	@Enumerated(EnumType.STRING)
	@Column(name = "availability_status", nullable = false)
	private Availability availability = Availability.OFFLINE;

	@ElementCollection
	@CollectionTable(name = "expert_specializations", joinColumns = @JoinColumn(name = "expert_id"))
	@Column(name = "specialization_id")
	private Set<UUID> specializationIds = new LinkedHashSet<>();

	@ElementCollection
	@CollectionTable(name = "expert_crops", joinColumns = @JoinColumn(name = "expert_id"))
	@Column(name = "crop_id")
	private Set<UUID> cropIds = new LinkedHashSet<>();

	@ElementCollection
	@CollectionTable(name = "expert_qualifications", joinColumns = @JoinColumn(name = "expert_id"))
	@OrderColumn(name = "sort_order")
	private List<Qualification> qualifications = new ArrayList<>();

	protected ExpertEntity() {
	}

	ExpertEntity(UUID userId) {
		this.userId = userId;
	}

	void applyProfile(ExpertProfileRequest r) {
		this.name = r.name().strip();
		this.email = blankToNull(r.email());
		this.yearsExperience = r.yearsExperience();
		this.bio = r.bio().strip();
		this.organization = blankToNull(r.organization());
		this.state = r.state().strip();
		this.district = r.district().strip();
		this.languages = new ArrayList<>(new LinkedHashSet<>(r.languages()));
		this.specializationIds = new LinkedHashSet<>(r.specializationIds());
		this.cropIds = new LinkedHashSet<>(r.cropIds() == null ? List.of() : r.cropIds());
		this.qualifications = new ArrayList<>(r.qualifications()
			.stream()
			.map(q -> new Qualification(q.degree().strip(), q.institution().strip(), q.yearCompleted()))
			.toList());
	}

	void setPhotoMediaId(UUID photoMediaId) {
		this.photoMediaId = photoMediaId;
	}

	void submit(Instant now) {
		this.status = VerificationStatus.PENDING;
		this.statusNote = null;
		this.submittedAt = now;
	}

	void changeStatus(VerificationStatus next, String note, Instant now) {
		this.status = next;
		this.statusNote = note;
		if (next == VerificationStatus.VERIFIED && verifiedAt == null) {
			this.verifiedAt = now;
		}
	}

	UUID getUserId() {
		return userId;
	}

	String getName() {
		return name;
	}

	String getEmail() {
		return email;
	}

	UUID getPhotoMediaId() {
		return photoMediaId;
	}

	int getYearsExperience() {
		return yearsExperience;
	}

	String getBio() {
		return bio;
	}

	String getOrganization() {
		return organization;
	}

	String getState() {
		return state;
	}

	String getDistrict() {
		return district;
	}

	List<String> getLanguages() {
		return languages;
	}

	VerificationStatus getStatus() {
		return status;
	}

	String getStatusNote() {
		return statusNote;
	}

	Instant getSubmittedAt() {
		return submittedAt;
	}

	Instant getVerifiedAt() {
		return verifiedAt;
	}

	BigDecimal getAverageRating() {
		return averageRating;
	}

	int getConsultationCount() {
		return consultationCount;
	}

	int getReviewCount() {
		return reviewCount;
	}

	Integer getMedianResponseMinutes() {
		return medianResponseMinutes;
	}

	Availability getAvailability() {
		return availability;
	}

	void setAvailability(Availability availability) {
		this.availability = availability;
	}

	Set<UUID> getSpecializationIds() {
		return specializationIds;
	}

	Set<UUID> getCropIds() {
		return cropIds;
	}

	List<Qualification> getQualifications() {
		return qualifications;
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

	@Embeddable
	record Qualification(@Column(nullable = false) String degree, @Column(nullable = false) String institution,
			@Column(name = "year_completed") Integer yearCompleted) {
	}
}
