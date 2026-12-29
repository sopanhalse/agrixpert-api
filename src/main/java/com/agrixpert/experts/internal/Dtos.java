package com.agrixpert.experts.internal;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.agrixpert.experts.Availability;
import com.agrixpert.experts.DocumentType;
import com.agrixpert.experts.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// ---- Expert's own profile -------------------------------------------------------------------

/**
 * The whole profile, saved at once. {@code photoUploadId} replaces the photo when given and keeps
 * the current one when left out. Languages are ISO 639-1 codes (en, hi, mr, ...).
 */
record ExpertProfileRequest(
		@NotBlank @Size(max = 120) String name,
		@Email @Size(max = 254) String email,
		UUID photoUploadId,
		@NotNull @Min(0) @Max(70) Integer yearsExperience,
		@NotBlank @Size(max = 1000) String bio,
		@Size(max = 160) String organization,
		@NotBlank @Size(max = 100) String state,
		@NotBlank @Size(max = 100) String district,
		@NotEmpty @Size(max = 10) List<@NotBlank @Pattern(regexp = "[a-z]{2}") String> languages,
		@NotEmpty @Size(max = 10) Set<@NotNull UUID> specializationIds,
		@Size(max = 30) List<@NotNull UUID> cropIds,
		@NotEmpty @Size(max = 10) List<@Valid @NotNull QualificationDto> qualifications) {
}

record QualificationDto(
		@Schema(requiredMode = REQUIRED) @NotBlank @Size(max = 160) String degree,
		@Schema(requiredMode = REQUIRED) @NotBlank @Size(max = 200) String institution,
		@Min(1950) @Max(2100) Integer yearCompleted) {
}

record AddDocumentRequest(@NotNull UUID uploadId, @NotNull DocumentType type) {
}

record SpecializationResponse(@Schema(requiredMode = REQUIRED) UUID id, @Schema(requiredMode = REQUIRED) String code,
		@Schema(requiredMode = REQUIRED) Map<String, String> names) {
}

record CropRef(@Schema(requiredMode = REQUIRED) UUID id, @Schema(requiredMode = REQUIRED) String code,
		@Schema(requiredMode = REQUIRED) Map<String, String> names) {
}

/** A document as its owner sees it. The file itself is only ever opened by admins. */
record DocumentResponse(@Schema(requiredMode = REQUIRED) UUID id, @Schema(requiredMode = REQUIRED) DocumentType type,
		@Schema(requiredMode = REQUIRED) DocumentStatus status,
		@Schema(requiredMode = REQUIRED) Instant uploadedAt) {
}

record ExpertProfileResponse(
		@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED) String name,
		String email,
		URI photoUrl,
		@Schema(requiredMode = REQUIRED) int yearsExperience,
		@Schema(requiredMode = REQUIRED) String bio,
		String organization,
		@Schema(requiredMode = REQUIRED) String state,
		@Schema(requiredMode = REQUIRED) String district,
		@Schema(requiredMode = REQUIRED) List<String> languages,
		@Schema(requiredMode = REQUIRED) List<SpecializationResponse> specializations,
		@Schema(requiredMode = REQUIRED) List<CropRef> crops,
		@Schema(requiredMode = REQUIRED) List<QualificationDto> qualifications) {
}

/**
 * The signed-in expert's account. {@code profile} is null until first saved. {@code statusNote} is
 * the admin's message (documents needed, or reason for rejection or suspension).
 * {@code missingForSubmission} lists what is still needed before "Submit for verification" works:
 * PROFILE, GOVERNMENT_ID, EDUCATION. {@code availability} is what the expert chose; null without a profile.
 */
record MyExpertResponse(
		@Schema(requiredMode = REQUIRED) VerificationStatus status,
		String statusNote,
		ExpertProfileResponse profile,
		@Schema(requiredMode = REQUIRED) List<DocumentResponse> documents,
		@Schema(requiredMode = REQUIRED) List<String> missingForSubmission,
		@Schema(requiredMode = REQUIRED) boolean editable,
		AvailabilityResponse availability) {
}

// ---- Availability ---------------------------------------------------------------------------

/** One working period in Indian time. {@code weekday}: 1 = Monday to 7 = Sunday. */
record WorkingDay(@Schema(requiredMode = REQUIRED) @Min(1) @Max(7) int weekday,
		@Schema(requiredMode = REQUIRED, type = "string", example = "09:00") @NotNull LocalTime from,
		@Schema(requiredMode = REQUIRED, type = "string", example = "18:00") @NotNull LocalTime to) {
}

/** Replaces both. {@code workingHours}: at most one period per weekday; empty means no fixed hours. */
record AvailabilityRequest(@NotNull Availability status,
		@NotNull @Size(max = 7) List<@Valid @NotNull WorkingDay> workingHours) {
}

record AvailabilityResponse(@Schema(requiredMode = REQUIRED) Availability status,
		@Schema(requiredMode = REQUIRED) List<WorkingDay> workingHours) {
}

// ---- Ranking --------------------------------------------------------------------------------

record RankingFactorResponse(@Schema(requiredMode = REQUIRED) RankingFactor factor,
		@Schema(requiredMode = REQUIRED) int weight) {
}

/** How experts are ranked, most important first (spec 3.8). */
record RankingResponse(@Schema(requiredMode = REQUIRED) List<RankingFactorResponse> factors,
		@Schema(requiredMode = REQUIRED) int minReviews) {
}

// ---- What farmers see ----------------------------------------------------------------------

/**
 * A verified expert's public profile. Contact details are never shown; farmers reach experts
 * through consultations (M4). {@code verifiedDocumentTypes} backs the "AgriXpert Verified Expert"
 * badge: which documents an admin checked. {@code availability} is already OFFLINE outside working
 * hours; {@code nextAvailableAt} is then the start of the next working period, if hours are set.
 */
record PublicExpertResponse(
		@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED) String name,
		URI photoUrl,
		@Schema(requiredMode = REQUIRED) int yearsExperience,
		@Schema(requiredMode = REQUIRED) String bio,
		String organization,
		@Schema(requiredMode = REQUIRED) String state,
		@Schema(requiredMode = REQUIRED) String district,
		@Schema(requiredMode = REQUIRED) List<String> languages,
		@Schema(requiredMode = REQUIRED) List<SpecializationResponse> specializations,
		@Schema(requiredMode = REQUIRED) List<CropRef> crops,
		@Schema(requiredMode = REQUIRED) List<QualificationDto> qualifications,
		@Schema(requiredMode = REQUIRED) List<DocumentType> verifiedDocumentTypes,
		@Schema(requiredMode = REQUIRED) Instant verifiedSince,
		BigDecimal averageRating,
		@Schema(requiredMode = REQUIRED) int consultationCount,
		@Schema(requiredMode = REQUIRED) int reviewCount,
		Integer medianResponseMinutes,
		@Schema(requiredMode = REQUIRED) Availability availability,
		Instant nextAvailableAt,
		@Schema(requiredMode = REQUIRED) List<WorkingDay> workingHours) {
}

// ---- Admin ---------------------------------------------------------------------------------

/** Admin decisions (spec 3.6). Every one is written to the audit log. */
enum ReviewAction {
	/** Pending → Under review: an admin has picked up the application. */
	START_REVIEW(Set.of(VerificationStatus.PENDING), VerificationStatus.UNDER_REVIEW, false),
	APPROVE(Set.of(VerificationStatus.PENDING, VerificationStatus.UNDER_REVIEW), VerificationStatus.VERIFIED, false),
	REJECT(Set.of(VerificationStatus.PENDING, VerificationStatus.UNDER_REVIEW), VerificationStatus.REJECTED, true),
	/** The reason is shown to the expert as the list of what to add. */
	REQUEST_DOCUMENTS(Set.of(VerificationStatus.PENDING, VerificationStatus.UNDER_REVIEW),
			VerificationStatus.NEEDS_MORE_DOCUMENTS, true),
	SUSPEND(Set.of(VerificationStatus.VERIFIED), VerificationStatus.SUSPENDED, true),
	REACTIVATE(Set.of(VerificationStatus.SUSPENDED), VerificationStatus.VERIFIED, true);

	final Set<VerificationStatus> from;
	final VerificationStatus to;
	final boolean reasonRequired;

	ReviewAction(Set<VerificationStatus> from, VerificationStatus to, boolean reasonRequired) {
		this.from = from;
		this.to = to;
		this.reasonRequired = reasonRequired;
	}
}

/**
 * {@code checkedDocumentIds}: for APPROVE, the documents the admin verified. Must include a
 * government ID. Ignored for other actions.
 */
record ReviewRequest(@NotNull ReviewAction action, @Size(max = 2000) String reason, List<UUID> checkedDocumentIds) {
}

record AdminExpertSummary(@Schema(requiredMode = REQUIRED) UUID id, @Schema(requiredMode = REQUIRED) String name,
		@Schema(requiredMode = REQUIRED) String state, @Schema(requiredMode = REQUIRED) String district,
		@Schema(requiredMode = REQUIRED) VerificationStatus status, Instant submittedAt,
		@Schema(requiredMode = REQUIRED) int documentCount) {
}

record AdminDocumentResponse(@Schema(requiredMode = REQUIRED) UUID id,
		@Schema(requiredMode = REQUIRED) DocumentType type, @Schema(requiredMode = REQUIRED) DocumentStatus status,
		@Schema(requiredMode = REQUIRED) Instant uploadedAt, Instant reviewedAt) {
}

record AdminExpertDetail(
		@Schema(requiredMode = REQUIRED) ExpertProfileResponse profile,
		@Schema(requiredMode = REQUIRED) String mobile,
		@Schema(requiredMode = REQUIRED) VerificationStatus status,
		String statusNote,
		Instant submittedAt,
		Instant verifiedAt,
		@Schema(requiredMode = REQUIRED) List<AdminDocumentResponse> documents,
		/** Actions allowed from the current status, for the admin UI's buttons. */
		@Schema(requiredMode = REQUIRED) List<ReviewAction> allowedActions) {
}

/** Signed link to one document, valid for a few minutes. Each request is audit-logged. */
record DocumentLinkResponse(@Schema(requiredMode = REQUIRED) URI url, @Schema(requiredMode = REQUIRED) Instant expiresAt) {
}
