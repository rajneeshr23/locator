package com.locator.geospatial.domain.entity;

import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.EntranceType;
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
@Table(name = "entrances")
public class EntranceEntity {

    @Id
    private UUID id;

    @Column(name = "building_id", nullable = false)
    private UUID buildingId;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "entrance_type", nullable = false, length = 40)
    private EntranceType entranceType;

    @Column(nullable = false, columnDefinition = "geometry(Point,4326)")
    private Point location;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "accessibility_metadata", columnDefinition = "jsonb")
    private Map<String, Object> accessibilityMetadata;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "access_restrictions", columnDefinition = "jsonb")
    private Map<String, Object> accessRestrictions;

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

    protected EntranceEntity() {
    }

    public EntranceEntity(
            UUID id,
            UUID buildingId,
            String name,
            EntranceType entranceType,
            Point location,
            Map<String, Object> accessibilityMetadata,
            Map<String, Object> accessRestrictions,
            double confidenceScore
    ) {
        this.id = id;
        this.buildingId = buildingId;
        this.name = name;
        this.entranceType = entranceType;
        this.location = location;
        this.accessibilityMetadata = accessibilityMetadata;
        this.accessRestrictions = accessRestrictions;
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
    public EntranceType getEntranceType() { return entranceType; }
    public void setEntranceType(EntranceType entranceType) { this.entranceType = entranceType; }
    public Point getLocation() { return location; }
    public void setLocation(Point location) { this.location = location; }
    public Map<String, Object> getAccessibilityMetadata() { return accessibilityMetadata; }
    public void setAccessibilityMetadata(Map<String, Object> accessibilityMetadata) { this.accessibilityMetadata = accessibilityMetadata; }
    public Map<String, Object> getAccessRestrictions() { return accessRestrictions; }
    public void setAccessRestrictions(Map<String, Object> accessRestrictions) { this.accessRestrictions = accessRestrictions; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(VerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
    public double getConfidenceScore() { return confidenceScore; }
    public void setConfidenceScore(double confidenceScore) { this.confidenceScore = confidenceScore; }
    public Instant getLastVerifiedAt() { return lastVerifiedAt; }
    public void setLastVerifiedAt(Instant lastVerifiedAt) { this.lastVerifiedAt = lastVerifiedAt; }
}
