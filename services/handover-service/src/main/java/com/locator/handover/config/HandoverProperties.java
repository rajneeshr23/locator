package com.locator.handover.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.handover")
public record HandoverProperties(
        long redisTtlSeconds,
        long requestTimeoutMs,
        String deliveryServiceUrl,
        String destinationServiceUrl,
        String geospatialServiceUrl,
        boolean geospatialGrpcEnabled,
        String geospatialGrpcTarget,
        boolean kafkaConsumersEnabled
) {
}
