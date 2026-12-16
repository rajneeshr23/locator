package com.locator.media.repository;

import com.locator.media.domain.entity.ReferenceImageEntity;
import com.locator.media.domain.model.MediaUploadStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReferenceImageRepository extends JpaRepository<ReferenceImageEntity, UUID> {

    List<ReferenceImageEntity> findByDestinationIdAndUploadStatusOrderByCreatedAtDesc(
            UUID destinationId, MediaUploadStatus uploadStatus);
}
