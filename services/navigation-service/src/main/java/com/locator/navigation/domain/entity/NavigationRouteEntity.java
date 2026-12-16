package com.locator.navigation.domain.entity;

import com.locator.navigation.domain.model.TravelProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "navigation_routes")
public class NavigationRouteEntity {

    @Id
    private UUID id;

    @Column(name = "delivery_id", nullable = false)
    private UUID deliveryId;

    @Column(name = "partner_id")
    private UUID partnerId;

    @Column(name = "destination_id")
    private UUID destinationId;

    @Column(name = "target_entrance_id")
    private UUID targetEntranceId;

    @Column(name = "target_handover_point_id")
    private UUID targetHandoverPointId;

    @Column(nullable = false, length = 32)
    private String provider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TravelProfile profile;

    @Column(name = "origin_latitude", nullable = false)
    private double originLatitude;

    @Column(name = "origin_longitude", nullable = false)
    private double originLongitude;

    @Column(name = "destination_latitude", nullable = false)
    private double destinationLatitude;

    @Column(name = "destination_longitude", nullable = false)
    private double destinationLongitude;

    @Column(name = "distance_meters", nullable = false)
    private double distanceMeters;

    @Column(name = "duration_seconds", nullable = false)
    private long durationSeconds;

    @Column(name = "encoded_polyline", nullable = false, columnDefinition = "text")
    private String encodedPolyline;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "steps_json", nullable = false, columnDefinition = "jsonb")
    private String stepsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "instructions_json", nullable = false, columnDefinition = "jsonb")
    private String instructionsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "alternatives_json", nullable = false, columnDefinition = "jsonb")
    private String alternativesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "last_50m_guidance_json", columnDefinition = "jsonb")
    private String last50mGuidanceJson;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "recalculated_from_route_id")
    private UUID recalculatedFromRouteId;

    @Column(name = "recalculation_reason", length = 200)
    private String recalculationReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NavigationRouteEntity() {
    }

    public NavigationRouteEntity(
            UUID id,
            UUID deliveryId,
            UUID partnerId,
            UUID destinationId,
            UUID targetEntranceId,
            UUID targetHandoverPointId,
            String provider,
            TravelProfile profile,
            double originLatitude,
            double originLongitude,
            double destinationLatitude,
            double destinationLongitude,
            double distanceMeters,
            long durationSeconds,
            String encodedPolyline,
            String stepsJson,
            String instructionsJson,
            String alternativesJson,
            String last50mGuidanceJson,
            UUID recalculatedFromRouteId,
            String recalculationReason
    ) {
        this.id = id;
        this.deliveryId = deliveryId;
        this.partnerId = partnerId;
        this.destinationId = destinationId;
        this.targetEntranceId = targetEntranceId;
        this.targetHandoverPointId = targetHandoverPointId;
        this.provider = provider;
        this.profile = profile;
        this.originLatitude = originLatitude;
        this.originLongitude = originLongitude;
        this.destinationLatitude = destinationLatitude;
        this.destinationLongitude = destinationLongitude;
        this.distanceMeters = distanceMeters;
        this.durationSeconds = durationSeconds;
        this.encodedPolyline = encodedPolyline;
        this.stepsJson = stepsJson;
        this.instructionsJson = instructionsJson;
        this.alternativesJson = alternativesJson;
        this.last50mGuidanceJson = last50mGuidanceJson;
        this.active = true;
        this.recalculatedFromRouteId = recalculatedFromRouteId;
        this.recalculationReason = recalculationReason;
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
    public UUID getDeliveryId() { return deliveryId; }
    public UUID getPartnerId() { return partnerId; }
    public UUID getDestinationId() { return destinationId; }
    public UUID getTargetEntranceId() { return targetEntranceId; }
    public UUID getTargetHandoverPointId() { return targetHandoverPointId; }
    public String getProvider() { return provider; }
    public TravelProfile getProfile() { return profile; }
    public double getOriginLatitude() { return originLatitude; }
    public double getOriginLongitude() { return originLongitude; }
    public double getDestinationLatitude() { return destinationLatitude; }
    public double getDestinationLongitude() { return destinationLongitude; }
    public double getDistanceMeters() { return distanceMeters; }
    public long getDurationSeconds() { return durationSeconds; }
    public String getEncodedPolyline() { return encodedPolyline; }
    public String getStepsJson() { return stepsJson; }
    public String getInstructionsJson() { return instructionsJson; }
    public String getAlternativesJson() { return alternativesJson; }
    public String getLast50mGuidanceJson() { return last50mGuidanceJson; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public UUID getRecalculatedFromRouteId() { return recalculatedFromRouteId; }
    public String getRecalculationReason() { return recalculationReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
