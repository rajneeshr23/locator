package com.locator.identity.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.security")
public record SecurityProperties(
        boolean allowAdminSelfRegistration
) {
}
