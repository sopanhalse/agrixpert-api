package com.agrixpert.users.internal;

import com.agrixpert.shared.security.CurrentUser;
import com.agrixpert.users.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Me")
class MeController {

	private final UserService service;

	MeController(UserService service) {
		this.service = service;
	}

	@GetMapping("/me")
	MeResponse me(@AuthenticationPrincipal Jwt jwt) {
		return service.me(CurrentUser.from(jwt).userId(), activeRole(jwt));
	}

	@PatchMapping("/me")
	MeResponse update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateMeRequest request) {
		return service.updateLanguage(CurrentUser.from(jwt).userId(), activeRole(jwt), request.language());
	}

	@PostMapping("/me/role")
	@Operation(summary = "For older app versions: choose FARMER or EXPERT once, then call /auth/refresh for a token with the "
			+ "role. Newer versions send the role to /auth/otp/verify instead.")
	MeResponse chooseRole(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChooseRoleRequest request) {
		return service.chooseRole(CurrentUser.from(jwt).userId(), request.role());
	}

	@PutMapping("/me/farmer-profile")
	@PreAuthorize("hasRole('FARMER')")
	MeResponse farmerProfile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody FarmerProfileRequest request) {
		return service.saveFarmerProfile(CurrentUser.from(jwt).userId(), request);
	}

	/** The role this session acts in, or null if none has been chosen. */
	private static Role activeRole(Jwt jwt) {
		return CurrentUser.from(jwt).role().map(Role::valueOf).orElse(null);
	}

	@GetMapping("/consents")
	List<ConsentResponse> consents(@AuthenticationPrincipal Jwt jwt) {
		return service.currentConsents(CurrentUser.from(jwt).userId());
	}

	@PostMapping("/consents")
	@ResponseStatus(HttpStatus.CREATED)
	ConsentResponse recordConsent(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RecordConsentRequest request) {
		return service.recordConsent(CurrentUser.from(jwt).userId(), request);
	}
}
