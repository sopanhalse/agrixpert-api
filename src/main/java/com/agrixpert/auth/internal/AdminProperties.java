package com.agrixpert.auth.internal;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Admin sign-in settings (spec 3.15).
 *
 * @param maxFailedAttempts wrong passwords or TOTP codes in a row before the account is locked
 * @param lockout how long a locked account stays locked
 * @param challengeTtl time allowed between the password step and the TOTP step
 * @param bootstrap first admin account, created at startup if set and not present yet
 * @param totpRequired authenticator code after the password. Mandatory (spec 3.15); may be switched
 *     off only with the "local" profile, for development on one PC. The API refuses to start
 *     otherwise.
 */
@ConfigurationProperties("agrixpert.admin")
record AdminProperties(int maxFailedAttempts, Duration lockout, Duration challengeTtl, Bootstrap bootstrap,
		boolean totpRequired) {

	AdminProperties {
		bootstrap = bootstrap == null ? new Bootstrap(null, null, null) : bootstrap;
	}

	record Bootstrap(String email, String password, String mobile) {

		boolean isSet() {
			return email != null && !email.isBlank() && password != null && !password.isBlank() && mobile != null
					&& !mobile.isBlank();
		}
	}
}
