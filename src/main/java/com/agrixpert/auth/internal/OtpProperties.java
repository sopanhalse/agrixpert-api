package com.agrixpert.auth.internal;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Proposed values from spec 3.1; final values are an open decision (section 11). */
@ConfigurationProperties("agrixpert.otp")
record OtpProperties(Duration ttl, int maxAttempts, Duration resendAfter, int maxPerMobilePerHour,
		int maxPerDevicePerHour, String hashSecret, String fixedCode, List<String> fixedCodeNumbers) {

	OtpProperties {
		fixedCodeNumbers = fixedCodeNumbers == null ? List.of()
				: fixedCodeNumbers.stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
	}

	boolean usesFixedCode(String e164Mobile) {
		return fixedCode != null && !fixedCode.isBlank() && fixedCodeNumbers.contains(e164Mobile);
	}
}
