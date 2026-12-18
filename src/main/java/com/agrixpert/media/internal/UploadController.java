package com.agrixpert.media.internal;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.agrixpert.media.MediaPurpose;
import com.agrixpert.shared.security.CurrentUser;
import com.agrixpert.users.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

record PresignRequest(@NotNull MediaPurpose purpose, @NotBlank String contentType, @NotNull @Positive Long sizeBytes) {
}

/** Upload with an HTTP PUT of the raw file to {@code uploadUrl}, sending {@code headers}. */
record PresignResponse(@Schema(requiredMode = REQUIRED) UUID uploadId, @Schema(requiredMode = REQUIRED) URI uploadUrl,
		@Schema(requiredMode = REQUIRED) String method, @Schema(requiredMode = REQUIRED) Map<String, String> headers,
		@Schema(requiredMode = REQUIRED) Instant expiresAt) {
}

@RestController
@RequestMapping("/api/v1/uploads")
@Tag(name = "Uploads")
class UploadController {

	private final MediaService service;

	UploadController(MediaService service) {
		this.service = service;
	}

	@PostMapping("/presign")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasAnyRole('FARMER', 'EXPERT')")
	@Operation(summary = "Get a signed URL to upload one file. Then pass uploadId to the record that uses it.")
	PresignResponse presign(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PresignRequest request) {
		CurrentUser user = CurrentUser.from(jwt);
		Role role = Role.valueOf(user.role().orElseThrow());
		return service.presign(user.userId(), role, request);
	}
}
