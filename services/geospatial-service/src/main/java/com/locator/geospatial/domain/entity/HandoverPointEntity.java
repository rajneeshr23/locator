package com.locator.geospatial.domain.entity;

import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.HandoverPointType;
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
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "handover_points")
public class HandoverPointEntity {

    @Id
    private UUID id;

    @Column(name = "building_id", nullable = false)
    private UUID buildingId;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "point_type", nullable = false, length = 40)
    private HandoverPointType pointType;

    @Column(nullable = false, columnDefinition = "geometry(Point,4326)")
    private Point location;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "accessibility_metadata", columnDefinition = "jsonb")
    private Map<String, Object> accessibilityMetadata;

    @Column(name = "navigation_instructions", length = 500)
    private String navigationInstructions;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 32)
    private VerificationStatus verificationStatus;

    @Column(name = "confidence_score", nullable = false)
    private double confidenceScore;

    @Column(name = "last_verified_at")
    private Instant lastVerifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HandoverPointEntity() {
    }

    public HandoverPointEntity(
            UUID id,
            UUID buildingId,
            String name,
            HandoverPointType pointType,
            Point location,
            Map<String, Object> accessibilityMetadata,
            String navigationInstructions,
            double confidenceScore
    ) {
        this.id = id;
        this.buildingId = buildingId;
        this.name = name;
        this.pointType = pointType;
        this.location = location;
        this.accessibilityMetadata = accessibilityMetadata;
        this.navigationInstructions = navigationInstructions;
        this.verificationStatus = VerificationStatus.UNVERIFIED;
        this.confidenceScore = confidenceScore;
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
    public UUID getBuildingId() { return buildingId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public HandoverPointType getPointType() { return pointType; }
    public void setPointType(HandoverPointType pointType) { this.pointType = pointType; }
    public Point getLocation() { return location; }
    public void setLocation(Point location) { this.location = location; }
    public Map<String, Object> getAccessibilityMetadata() { return accessibilityMetadata; }
    public void setAccessibilityMetadata(Map<String, Object> accessibilityMetadata) { this.accessibilityMetadata = accessibilityMetadata; }
    public String getNavigationInstructions() { return navigationInstructions; }
    public void setNavigationInstructions(String navigationInstructions) { this.navigationInstructions = navigationInstructions; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(VerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
    public double getConfidenceScore() { return confidenceScore; }
    public void setConfidenceScore(double confidenceScore) { this.confidenceScore = confidenceScore; }
    public Instant getLastVerifiedAt() { return lastVerifiedAt; }
    public void setLastVerifiedAt(Instant lastVerifiedAt) { this.lastVerifiedAt = lastVerifiedAt; }
}
