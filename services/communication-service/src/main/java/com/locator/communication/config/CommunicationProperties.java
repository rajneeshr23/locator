package com.locator.communication.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.communication")
public record CommunicationProperties(
        boolean translationGrpcEnabled,
        String translationGrpcTarget,
        String translationServiceUrl,
        long translationTimeoutMs
) {
}
