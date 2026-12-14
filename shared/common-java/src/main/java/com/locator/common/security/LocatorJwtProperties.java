package com.locator.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.security.jwt")
public record LocatorJwtProperties(
        String issuer,
        String publicKeyPem,
        String jwksUri
) {
}
