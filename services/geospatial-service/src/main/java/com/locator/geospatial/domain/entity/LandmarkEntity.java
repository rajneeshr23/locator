package com.locator.geospatial.domain.entity;

import com.locator.common.domain.VerificationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.locationtech.jts.geom.Point;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "landmarks")
public class LandmarkEntity {

    @Id
    private UUID id;

    @Column(name = "building_id", nullable = false)
    private UUID buildingId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(name = "landmark_type", nullable = false, length = 64)
    private String landmarkType;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, columnDefinition = "geometry(Point,4326)")
    private Point location;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 32)
    private VerificationStatus verificationStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LandmarkEntity() {
    }

    public LandmarkEntity(
            UUID id,
            UUID buildingId,
            String name,
            String landmarkType,
            String description,
            Point location
    ) {
        this.id = id;
        this.buildingId = buildingId;
        this.name = name;
        this.landmarkType = landmarkType;
        this.description = description;
        this.location = location;
        this.verificationStatus = VerificationStatus.UNVERIFIED;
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
    public String getLandmarkType() { return landmarkType; }
    public String getDescription() { return description; }
    public Point getLocation() { return location; }
    public void setLocation(Point location) { this.location = location; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(VerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
}
