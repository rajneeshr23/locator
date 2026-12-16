package com.locator.media.dto.response;

import com.locator.media.domain.model.ImageAnalysisStatus;
import com.locator.media.domain.model.MediaCategory;
import com.locator.media.domain.model.MediaUploadStatus;

import java.time.Instant;
import java.util.UUID;

public record MediaMetadataResponse(
        UUID id,
        UUID ownerId,
        MediaCategory category,
        UUID destinationId,
        UUID entranceId,
        UUID handoverPointId,
        String storageKey,
        String thumbnailStorageKey,
        String contentType,
        long fileSizeBytes,
        String sha256Checksum,
        String description,
        MediaUploadStatus uploadStatus,
        ImageAnalysisStatus analysisStatus,
        String downloadUrl,
        String thumbnailUrl,
        Instant urlExpiresAt,
        Instant createdAt,
        Instant updatedAt,
        Instant expiresAt
) {
}
