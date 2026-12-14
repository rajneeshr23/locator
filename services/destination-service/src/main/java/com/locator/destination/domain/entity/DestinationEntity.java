package com.locator.destination.domain.entity;

import com.locator.common.domain.VerificationStatus;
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
@Table(name = "destinations")
public class DestinationEntity {

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 500)
    private String address;

    @Column(name = "building_id")
    private UUID buildingId;

    @Column(name = "building_name", length = 160)
    private String buildingName;

    @Column(length = 60)
    private String tower;

    @Column(length = 30)
    private String floor;

    @Column(name = "flat_number", length = 40)
    private String flatNumber;

    @Column(name = "landmark_notes", length = 500)
    private String landmarkNotes;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(name = "location_accuracy")
    private Double locationAccuracy;

    @Column(name = "preferred_entrance_id")
    private UUID preferredEntranceId;

    @Column(name = "preferred_handover_point_id")
    private UUID preferredHandoverPointId;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 32)
    private VerificationStatus verificationStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DestinationEntity() {
    }

    public DestinationEntity(
            UUID id,
            UUID customerId,
            String name,
            String address,
            UUID buildingId,
            String buildingName,
            String tower,
            String floor,
            String flatNumber,
            String landmarkNotes,
            double latitude,
            double longitude,
            Double locationAccuracy,
            UUID preferredEntranceId,
            UUID preferredHandoverPointId
    ) {
        this.id = id;
        this.customerId = customerId;
        this.name = name;
        this.address = address;
        this.buildingId = buildingId;
        this.buildingName = buildingName;
        this.tower = tower;
        this.floor = floor;
        this.flatNumber = flatNumber;
        this.landmarkNotes = landmarkNotes;
        this.latitude = latitude;
        this.longitude = longitude;
        this.locationAccuracy = locationAccuracy;
        this.preferredEntranceId = preferredEntranceId;
        this.preferredHandoverPointId = preferredHandoverPointId;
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
    public UUID getCustomerId() { return customerId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public UUID getBuildingId() { return buildingId; }
    public void setBuildingId(UUID buildingId) { this.buildingId = buildingId; }
    public String getBuildingName() { return buildingName; }
    public void setBuildingName(String buildingName) { this.buildingName = buildingName; }
    public String getTower() { return tower; }
    public void setTower(String tower) { this.tower = tower; }
    public String getFloor() { return floor; }
    public void setFloor(String floor) { this.floor = floor; }
    public String getFlatNumber() { return flatNumber; }
    public void setFlatNumber(String flatNumber) { this.flatNumber = flatNumber; }
    public String getLandmarkNotes() { return landmarkNotes; }
    public void setLandmarkNotes(String landmarkNotes) { this.landmarkNotes = landmarkNotes; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public Double getLocationAccuracy() { return locationAccuracy; }
    public void setLocationAccuracy(Double locationAccuracy) { this.locationAccuracy = locationAccuracy; }
    public UUID getPreferredEntranceId() { return preferredEntranceId; }
    public void setPreferredEntranceId(UUID preferredEntranceId) { this.preferredEntranceId = preferredEntranceId; }
    public UUID getPreferredHandoverPointId() { return preferredHandoverPointId; }
    public void setPreferredHandoverPointId(UUID preferredHandoverPointId) { this.preferredHandoverPointId = preferredHandoverPointId; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
