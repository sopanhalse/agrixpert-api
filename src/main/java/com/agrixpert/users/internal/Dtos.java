package com.agrixpert.users.internal;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.agrixpert.shared.web.Languages;
import com.agrixpert.users.ConsentType;
import com.agrixpert.users.Role;
import com.agrixpert.users.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/**
 * {@code role} is the role this sign-in acts in, null until chosen. {@code farmerProfile} is null until
 * the user registers as a farmer, whatever role they are acting in.
 */
record MeResponse(@Schema(requiredMode = REQUIRED) UUID id, @Schema(requiredMode = REQUIRED) String mobile,
		Role role, @Schema(requiredMode = REQUIRED) String language,
		@Schema(requiredMode = REQUIRED) UserStatus status, FarmerProfileResponse farmerProfile,
		@Schema(requiredMode = REQUIRED) boolean registrationComplete) {
}

record UpdateMeRequest(@Pattern(regexp = Languages.PATTERN) String language) {
}

/** Only FARMER or EXPERT can be chosen in the app. */
record ChooseRoleRequest(@NotNull Role role) {
}

record FarmerProfileRequest(
		@NotBlank @Size(max = 120) String name,
		@NotBlank @Size(max = 100) String state,
		@NotBlank @Size(max = 100) String district,
		@NotBlank @Size(max = 100) String taluka,
		@NotBlank @Size(max = 100) String village,
		@Email @Size(max = 254) String email,
		@Min(0) @Max(80) Integer experienceYears) {
}

record FarmerProfileResponse(@Schema(requiredMode = REQUIRED) String name,
		@Schema(requiredMode = REQUIRED) String state, @Schema(requiredMode = REQUIRED) String district,
		@Schema(requiredMode = REQUIRED) String taluka, @Schema(requiredMode = REQUIRED) String village,
		String email, Integer experienceYears) {
}

record RecordConsentRequest(@NotNull ConsentType type, @NotNull Boolean granted,
		@NotBlank @Size(max = 20) String policyVersion) {
}

record ConsentResponse(@Schema(requiredMode = REQUIRED) ConsentType type,
		@Schema(requiredMode = REQUIRED) boolean granted, @Schema(requiredMode = REQUIRED) String policyVersion,
		@Schema(requiredMode = REQUIRED) Instant recordedAt) {
}
