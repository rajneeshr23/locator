package com.locator.geospatial.domain.entity;

import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.GeospatialEntityType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "location_verifications")
public class LocationVerificationEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "entity_type", nullable = false, length = 32)
    private GeospatialEntityType entityType;

    @Column(name = "entity_id", nullable = false)
    private UUID entityId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 32)
    private VerificationStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 32)
    private VerificationStatus newStatus;

    @Column(name = "verified_by", nullable = false)
    private UUID verifiedBy;

    @Column(length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LocationVerificationEntity() {
    }

    public LocationVerificationEntity(
            UUID id,
            GeospatialEntityType entityType,
            UUID entityId,
            VerificationStatus previousStatus,
            VerificationStatus newStatus,
            UUID verifiedBy,
            String reason,
            Instant createdAt
    ) {
        this.id = id;
        this.entityType = entityType;
        this.entityId = entityId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.verifiedBy = verifiedBy;
        this.reason = reason;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public GeospatialEntityType getEntityType() { return entityType; }
    public UUID getEntityId() { return entityId; }
    public VerificationStatus getPreviousStatus() { return previousStatus; }
    public VerificationStatus getNewStatus() { return newStatus; }
    public UUID getVerifiedBy() { return verifiedBy; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
