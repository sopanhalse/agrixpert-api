package com.agrixpert.auth.internal;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import com.agrixpert.shared.web.PhoneNumbers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code deviceId} is used only when the authenticator step is switched off (local development). */
record AdminLoginRequest(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 200) String password,
		@Size(max = 100) String deviceId) {
}

/**
 * Pass {@code loginToken} to /admin/auth/totp. When {@code totpSetupRequired} is true, show
 * {@code otpauthUri} as a QR code (and {@code totpSecret} for typing in) so the admin can add the
 * account to an authenticator app first. When the authenticator step is switched off (local
 * development only), {@code tokens} is filled in instead and there is no second step.
 */
record AdminLoginResponse(String loginToken, Instant expiresAt,
		@Schema(requiredMode = REQUIRED) boolean totpSetupRequired, String totpSecret, String otpauthUri,
		TokenResponse tokens) {
}

record AdminTotpRequest(@NotBlank @Size(max = 200) String loginToken, @NotBlank @Pattern(regexp = "\\d{6}") String code,
		@NotBlank @Size(max = 100) String deviceId) {
}

@RestController
@RequestMapping("/api/v1/admin/auth")
@Tag(name = "Admin auth")
class AdminAuthController {

	private final AdminAuthService service;

	AdminAuthController(AdminAuthService service) {
		this.service = service;
	}

	@PostMapping("/login")
	@SecurityRequirements
	@Operation(summary = "Step 1 of admin sign-in: email and password")
	AdminLoginResponse login(@Valid @RequestBody AdminLoginRequest request) {
		return service.login(request);
	}

	@PostMapping("/totp")
	@SecurityRequirements
	@Operation(summary = "Step 2 of admin sign-in: authenticator code. Returns access and refresh tokens.")
	TokenResponse totp(@Valid @RequestBody AdminTotpRequest request) {
		return service.verifyTotp(request);
	}
}

/**
 * Creates the first admin from AGRIXPERT_ADMIN_BOOTSTRAP_* settings if it does not exist. Remove the
 * settings after the first deploy; further admins are added the same way, one at a time.
 */
@Component
class AdminBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

	private final AdminAuthService service;
	private final AdminProperties props;

	AdminBootstrap(AdminAuthService service, AdminProperties props) {
		this.service = service;
		this.props = props;
	}

	@Override
	public void run(ApplicationArguments args) {
		AdminProperties.Bootstrap b = props.bootstrap();
		if (!b.isSet()) {
			return;
		}
		String mobile = PhoneNumbers.normalizeIndianMobile(b.mobile());
		if (service.ensureAdmin(b.email(), b.password(), mobile)) {
			log.info("Created admin account {}. Sign in to the admin portal to set up the authenticator app.",
					b.email());
		}
	}
}
