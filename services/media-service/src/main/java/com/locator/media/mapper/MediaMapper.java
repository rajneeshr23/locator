package com.locator.media.mapper;

import com.locator.media.domain.entity.ReferenceImageEntity;
import com.locator.media.dto.response.MediaMetadataResponse;
import com.locator.media.dto.response.SignedUrlResponse;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class MediaMapper {

    public MediaMetadataResponse toMetadataResponse(
            ReferenceImageEntity entity,
            String downloadUrl,
            String thumbnailUrl,
            Instant urlExpiresAt
    ) {
        return new MediaMetadataResponse(
                entity.getId(),
                entity.getOwnerId(),
                entity.getCategory(),
                entity.getDestinationId(),
                entity.getEntranceId(),
                entity.getHandoverPointId(),
                entity.getStorageKey(),
                entity.getThumbnailStorageKey(),
                entity.getContentType(),
                entity.getFileSizeBytes(),
                entity.getSha256Checksum(),
                entity.getDescription(),
                entity.getUploadStatus(),
                entity.getAnalysisStatus(),
                downloadUrl,
                thumbnailUrl,
                urlExpiresAt,
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getExpiresAt()
        );
    }

    public SignedUrlResponse toSignedUrlResponse(
            ReferenceImageEntity entity,
            String downloadUrl,
            String thumbnailUrl,
            Instant expiresAt
    ) {
        return new SignedUrlResponse(
                entity.getId(),
                downloadUrl,
                thumbnailUrl,
                expiresAt
        );
    }
}
