package com.locator.media.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.storage")
public record StorageProperties(
        String endpoint,
        String publicEndpoint,
        String accessKey,
        String secretKey,
        String bucket,
        String region,
        long presignTtlSeconds,
        long maxFileSizeBytes,
        long retentionDays
) {
}
