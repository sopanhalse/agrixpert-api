package com.agrixpert.auth.internal;

import com.agrixpert.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
class AuthController {

	private final OtpService otpService;
	private final SessionService sessionService;

	AuthController(OtpService otpService, SessionService sessionService) {
		this.otpService = otpService;
		this.sessionService = sessionService;
	}

	@PostMapping("/otp/request")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@SecurityRequirements
	OtpRequestResponse requestOtp(@Valid @RequestBody OtpRequest request) {
		return otpService.request(request);
	}

	@PostMapping("/otp/verify")
	@SecurityRequirements
	TokenResponse verifyOtp(@Valid @RequestBody OtpVerifyRequest request) {
		return otpService.verify(request);
	}

	@PostMapping("/refresh")
	@SecurityRequirements
	TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
		return sessionService.refresh(request.refreshToken());
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logout(@AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) LogoutRequest request) {
		sessionService.logout(CurrentUser.from(jwt), request != null && request.allDevices());
	}
}
