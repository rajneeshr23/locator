package com.locator.feedback.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.feedback")
public record FeedbackProperties(
        int reviewEligibilityThreshold,
        long reviewWindowHours,
        String geospatialServiceUrl,
        long geospatialSyncTimeoutMs
) {
}
