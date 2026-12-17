package com.locator.geospatial.domain.entity;

import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.PathType;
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
import org.locationtech.jts.geom.LineString;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "access_paths")
public class AccessPathEntity {

    @Id
    private UUID id;

    @Column(name = "building_id", nullable = false)
    private UUID buildingId;

    @Column(name = "source_node_id", nullable = false)
    private UUID sourceNodeId;

    @Column(name = "destination_node_id", nullable = false)
    private UUID destinationNodeId;

    @Column(name = "path_geometry", nullable = false, columnDefinition = "geometry(LineString,4326)")
    private LineString pathGeometry;

    @Enumerated(EnumType.STRING)
    @Column(name = "path_type", nullable = false, length = 40)
    private PathType pathType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "accessibility_metadata", columnDefinition = "jsonb")
    private Map<String, Object> accessibilityMetadata;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 32)
    private VerificationStatus verificationStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AccessPathEntity() {
    }

    public AccessPathEntity(
            UUID id,
            UUID buildingId,
            UUID sourceNodeId,
            UUID destinationNodeId,
            LineString pathGeometry,
            PathType pathType,
            Map<String, Object> accessibilityMetadata
    ) {
        this.id = id;
        this.buildingId = buildingId;
        this.sourceNodeId = sourceNodeId;
        this.destinationNodeId = destinationNodeId;
        this.pathGeometry = pathGeometry;
        this.pathType = pathType;
        this.accessibilityMetadata = accessibilityMetadata;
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
    public UUID getSourceNodeId() { return sourceNodeId; }
    public UUID getDestinationNodeId() { return destinationNodeId; }
    public LineString getPathGeometry() { return pathGeometry; }
    public PathType getPathType() { return pathType; }
    public Map<String, Object> getAccessibilityMetadata() { return accessibilityMetadata; }
    public void setAccessibilityMetadata(Map<String, Object> accessibilityMetadata) { this.accessibilityMetadata = accessibilityMetadata; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(VerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
}
