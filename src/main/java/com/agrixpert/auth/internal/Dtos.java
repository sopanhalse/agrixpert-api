package com.agrixpert.auth.internal;

import com.agrixpert.shared.web.Languages;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.agrixpert.users.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

record OtpRequest(@NotBlank @Size(max = 20) String mobile, @NotBlank @Size(max = 100) String deviceId) {
}

record OtpRequestResponse(@Schema(requiredMode = REQUIRED) long expiresInSeconds,
		@Schema(requiredMode = REQUIRED) long resendAfterSeconds) {
}

/**
 * {@code role} is the role to act in for this sign-in, FARMER or EXPERT. One number can use both.
 * Older app versions leave it out and choose with POST /me/role.
 */
record OtpVerifyRequest(
		@NotBlank @Size(max = 20) String mobile,
		@NotBlank @Pattern(regexp = "\\d{6}") String code,
		@NotBlank @Size(max = 100) String deviceId,
		@Size(max = 120) String deviceName,
		@Pattern(regexp = Languages.PATTERN) String language,
		Role role) {
}

record RefreshRequest(@NotBlank @Size(max = 200) String refreshToken) {
}

record LogoutRequest(boolean allDevices) {
}

/** {@code role} is the role this session acts in; null until one is chosen. */
record TokenResponse(@Schema(requiredMode = REQUIRED) String accessToken,
		@Schema(requiredMode = REQUIRED) long accessTokenExpiresIn,
		@Schema(requiredMode = REQUIRED) String refreshToken,
		@Schema(requiredMode = REQUIRED) Instant refreshTokenExpiresAt,
		@Schema(requiredMode = REQUIRED) UUID userId, Role role,
		@Schema(requiredMode = REQUIRED) String language) {
}
