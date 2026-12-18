package com.agrixpert.shared.security;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

/** Identity taken from a verified access token. Inject with {@code @AuthenticationPrincipal Jwt}. */
public record CurrentUser(UUID userId, Optional<String> role, UUID sessionId) {

	public static final String ROLE_CLAIM = "role";
	public static final String SESSION_CLAIM = "sid";

	public static CurrentUser from(Jwt jwt) {
		return new CurrentUser(UUID.fromString(jwt.getSubject()), Optional.ofNullable(jwt.getClaimAsString(ROLE_CLAIM)),
				UUID.fromString(jwt.getClaimAsString(SESSION_CLAIM)));
	}

	public static CurrentUser from(Authentication authentication) {
		return from((Jwt) authentication.getPrincipal());
	}
}
