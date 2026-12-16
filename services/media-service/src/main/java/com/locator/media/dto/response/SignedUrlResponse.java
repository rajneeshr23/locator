package com.locator.media.dto.response;

import java.time.Instant;
import java.util.UUID;

public record SignedUrlResponse(
        UUID mediaId,
        String downloadUrl,
        String thumbnailUrl,
        Instant expiresAt
) {
}
