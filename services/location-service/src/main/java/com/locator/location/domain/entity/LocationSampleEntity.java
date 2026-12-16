package com.locator.location.domain.entity;

import com.locator.location.domain.model.EstimationMode;
import com.locator.location.domain.model.LocationSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "location_samples")
public class LocationSampleEntity {

    @Id
    private UUID id;

    @Column(name = "delivery_id", nullable = false)
    private UUID deliveryId;

    @Column(name = "partner_id", nullable = false)
    private UUID partnerId;

    @Column(name = "raw_latitude", nullable = false)
    private double rawLatitude;

    @Column(name = "raw_longitude", nullable = false)
    private double rawLongitude;

    @Column(name = "estimated_latitude", nullable = false)
    private double estimatedLatitude;

    @Column(name = "estimated_longitude", nullable = false)
    private double estimatedLongitude;

    @Column(name = "accuracy_meters", nullable = false)
    private double accuracyMeters;

    @Column(name = "speed_mps")
    private Double speedMps;

    @Column(name = "bearing_degrees")
    private Double bearingDegrees;

    @Column(name = "confidence_score", nullable = false)
    private double confidenceScore;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private LocationSource source;

    @Enumerated(EnumType.STRING)
    @Column(name = "estimation_mode", nullable = false, length = 24)
    private EstimationMode estimationMode;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LocationSampleEntity() {
    }

    public LocationSampleEntity(
            UUID id,
            UUID deliveryId,
            UUID partnerId,
            double rawLatitude,
            double rawLongitude,
            double estimatedLatitude,
            double estimatedLongitude,
            double accuracyMeters,
            Double speedMps,
            Double bearingDegrees,
            double confidenceScore,
            LocationSource source,
            EstimationMode estimationMode,
            Instant recordedAt
    ) {
        this.id = id;
        this.deliveryId = deliveryId;
        this.partnerId = partnerId;
        this.rawLatitude = rawLatitude;
        this.rawLongitude = rawLongitude;
        this.estimatedLatitude = estimatedLatitude;
        this.estimatedLongitude = estimatedLongitude;
        this.accuracyMeters = accuracyMeters;
        this.speedMps = speedMps;
        this.bearingDegrees = bearingDegrees;
        this.confidenceScore = confidenceScore;
        this.source = source;
        this.estimationMode = estimationMode;
        this.recordedAt = recordedAt;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getDeliveryId() { return deliveryId; }
    public UUID getPartnerId() { return partnerId; }
    public double getRawLatitude() { return rawLatitude; }
    public double getRawLongitude() { return rawLongitude; }
    public double getEstimatedLatitude() { return estimatedLatitude; }
    public double getEstimatedLongitude() { return estimatedLongitude; }
    public double getAccuracyMeters() { return accuracyMeters; }
    public Double getSpeedMps() { return speedMps; }
    public Double getBearingDegrees() { return bearingDegrees; }
    public double getConfidenceScore() { return confidenceScore; }
    public LocationSource getSource() { return source; }
    public EstimationMode getEstimationMode() { return estimationMode; }
    public Instant getRecordedAt() { return recordedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
