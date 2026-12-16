package com.locator.navigation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.navigation")
public record NavigationProperties(
        String provider,
        String mapboxAccessToken,
        String mapboxBaseUrl,
        long redisTtlSeconds,
        long requestTimeoutMs,
        String destinationServiceUrl,
        String geospatialServiceUrl,
        boolean geospatialGrpcEnabled,
        String geospatialGrpcTarget
) {
}
