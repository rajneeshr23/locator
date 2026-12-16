package com.locator.media.domain.entity;

import com.locator.media.domain.model.ImageAnalysisStatus;
import com.locator.media.domain.model.MediaCategory;
import com.locator.media.domain.model.MediaUploadStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reference_images")
public class ReferenceImageEntity {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private MediaCategory category;

    @Column(name = "destination_id")
    private UUID destinationId;

    @Column(name = "entrance_id")
    private UUID entranceId;

    @Column(name = "handover_point_id")
    private UUID handoverPointId;

    @Column(name = "storage_key", nullable = false, unique = true, length = 500)
    private String storageKey;

    @Column(name = "thumbnail_storage_key", length = 500)
    private String thumbnailStorageKey;

    @Column(name = "content_type", nullable = false, length = 64)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "sha256_checksum", length = 64)
    private String sha256Checksum;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "upload_status", nullable = false, length = 24)
    private MediaUploadStatus uploadStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "analysis_status", nullable = false, length = 24)
    private ImageAnalysisStatus analysisStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    protected ReferenceImageEntity() {
    }

    public ReferenceImageEntity(
            UUID id,
            UUID ownerId,
            MediaCategory category,
            UUID destinationId,
            UUID entranceId,
            UUID handoverPointId,
            String storageKey,
            String contentType,
            long fileSizeBytes,
            String description,
            Instant expiresAt
    ) {
        this.id = id;
        this.ownerId = ownerId;
        this.category = category;
        this.destinationId = destinationId;
        this.entranceId = entranceId;
        this.handoverPointId = handoverPointId;
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.fileSizeBytes = fileSizeBytes;
        this.description = description;
        this.uploadStatus = MediaUploadStatus.PENDING_UPLOAD;
        this.analysisStatus = ImageAnalysisStatus.PENDING;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOwnerId() { return ownerId; }
    public MediaCategory getCategory() { return category; }
    public UUID getDestinationId() { return destinationId; }
    public UUID getEntranceId() { return entranceId; }
    public UUID getHandoverPointId() { return handoverPointId; }
    public String getStorageKey() { return storageKey; }
    public String getThumbnailStorageKey() { return thumbnailStorageKey; }
    public void setThumbnailStorageKey(String thumbnailStorageKey) { this.thumbnailStorageKey = thumbnailStorageKey; }
    public String getContentType() { return contentType; }
    public long getFileSizeBytes() { return fileSizeBytes; }
    public void setFileSizeBytes(long fileSizeBytes) { this.fileSizeBytes = fileSizeBytes; }
    public String getSha256Checksum() { return sha256Checksum; }
    public void setSha256Checksum(String sha256Checksum) { this.sha256Checksum = sha256Checksum; }
    public String getDescription() { return description; }
    public MediaUploadStatus getUploadStatus() { return uploadStatus; }
    public void setUploadStatus(MediaUploadStatus uploadStatus) { this.uploadStatus = uploadStatus; }
    public ImageAnalysisStatus getAnalysisStatus() { return analysisStatus; }
    public void setAnalysisStatus(ImageAnalysisStatus analysisStatus) { this.analysisStatus = analysisStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getExpiresAt() { return expiresAt; }
}
