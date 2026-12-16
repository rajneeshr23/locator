package com.locator.media.dto.response;

import com.locator.media.domain.model.MediaCategory;

import java.time.Instant;
import java.util.UUID;

public record UploadUrlResponse(
        UUID mediaId,
        MediaCategory category,
        String uploadUrl,
        String storageKey,
        Instant expiresAt
) {
}
