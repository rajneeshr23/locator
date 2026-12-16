package com.locator.handover.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "visual_cue_summaries")
public class VisualCueSummaryEntity {

    @Id
    @Column(name = "media_id")
    private UUID mediaId;

    @Column(name = "destination_id")
    private UUID destinationId;

    @Column(name = "entrance_id")
    private UUID entranceId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "landmarks_json", nullable = false, columnDefinition = "jsonb")
    private String landmarksJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "detected_text_json", nullable = false, columnDefinition = "jsonb")
    private String detectedTextJson;

    @Column(columnDefinition = "text")
    private String description;

    private Double confidence;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected VisualCueSummaryEntity() {
    }

    public VisualCueSummaryEntity(
            UUID mediaId,
            UUID destinationId,
            UUID entranceId,
            String landmarksJson,
            String detectedTextJson,
            String description,
            Double confidence,
            Instant updatedAt
    ) {
        this.mediaId = mediaId;
        this.destinationId = destinationId;
        this.entranceId = entranceId;
        this.landmarksJson = landmarksJson;
        this.detectedTextJson = detectedTextJson;
        this.description = description;
        this.confidence = confidence;
        this.updatedAt = updatedAt;
    }

    public UUID getMediaId() { return mediaId; }
    public UUID getDestinationId() { return destinationId; }
    public UUID getEntranceId() { return entranceId; }
    public String getLandmarksJson() { return landmarksJson; }
    public String getDetectedTextJson() { return detectedTextJson; }
    public String getDescription() { return description; }
    public Double getConfidence() { return confidence; }
    public Instant getUpdatedAt() { return updatedAt; }
}
