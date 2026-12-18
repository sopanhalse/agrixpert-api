package com.agrixpert.shared.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("agrixpert.jwt")
public record JwtProperties(String issuer, Duration accessTokenTtl, Duration refreshTokenTtl, String privateKey,
		String publicKey, boolean allowEphemeralKeys) {
}
