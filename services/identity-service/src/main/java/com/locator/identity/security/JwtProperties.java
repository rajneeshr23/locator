package com.locator.identity.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.security.jwt")
public record JwtProperties(
        String issuer,
        String keyId,
        long accessTokenTtlSeconds,
        long refreshTokenTtlSeconds,
        String privateKeyPem,
        String publicKeyPem
) {
}
