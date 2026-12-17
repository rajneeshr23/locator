package com.locator.feedback.domain.entity;

import com.locator.feedback.domain.model.FeedbackReviewStatus;
import com.locator.feedback.domain.model.ReportCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "feedback_reports")
public class FeedbackReportEntity {

    @Id
    private UUID id;

    @Column(name = "reporter_id", nullable = false)
    private UUID reporterId;

    @Column(name = "reporter_role", nullable = false)
    private String reporterRole;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Column(name = "target_entity_type", nullable = false)
    private String targetEntityType;

    @Column(name = "delivery_id")
    private UUID deliveryId;

    @Column(name = "destination_id")
    private UUID destinationId;

    @Column(name = "building_id")
    private UUID buildingId;

    @Column(name = "entrance_id")
    private UUID entranceId;

    @Column(name = "handover_point_id")
    private UUID handoverPointId;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_category", nullable = false)
    private ReportCategory reportCategory;

    @Column(nullable = false, length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false)
    private FeedbackReviewStatus reviewStatus;

    @Column(name = "review_reason", length = 500)
    private String reviewReason;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "current_latitude")
    private Double currentLatitude;

    @Column(name = "current_longitude")
    private Double currentLongitude;

    @Column(name = "current_entrance_id")
    private UUID currentEntranceId;

    @Column(name = "current_handover_point_id")
    private UUID currentHandoverPointId;

    @Column(name = "current_access_notes", length = 500)
    private String currentAccessNotes;

    @Column(name = "proposed_latitude")
    private Double proposedLatitude;

    @Column(name = "proposed_longitude")
    private Double proposedLongitude;

    @Column(name = "proposed_entrance_id")
    private UUID proposedEntranceId;

    @Column(name = "proposed_handover_point_id")
    private UUID proposedHandoverPointId;

    @Column(name = "proposed_access_notes", length = 500)
    private String proposedAccessNotes;

    @Column(name = "supporting_media_id")
    private UUID supportingMediaId;

    @Column(name = "proposal_applied", nullable = false)
    private boolean proposalApplied = false;

    @Column(name = "geospatial_sync_status", nullable = false)
    private String geospatialSyncStatus = "NOT_APPLICABLE";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FeedbackReportEntity() {
    }

    public FeedbackReportEntity(
            UUID id,
            UUID reporterId,
            String reporterRole,
            UUID targetId,
            String targetEntityType,
            UUID deliveryId,
            UUID destinationId,
            UUID buildingId,
            UUID entranceId,
            UUID handoverPointId,
            ReportCategory reportCategory,
            String description,
            FeedbackReviewStatus initialStatus,
            Double currentLatitude,
            Double currentLongitude,
            UUID currentEntranceId,
            UUID currentHandoverPointId,
            String currentAccessNotes,
            Double proposedLatitude,
            Double proposedLongitude,
            UUID proposedEntranceId,
            UUID proposedHandoverPointId,
            String proposedAccessNotes,
            UUID supportingMediaId,
            Instant now
    ) {
        this.id = id;
        this.reporterId = reporterId;
        this.reporterRole = reporterRole;
        this.targetId = targetId;
        this.targetEntityType = targetEntityType;
        this.deliveryId = deliveryId;
        this.destinationId = destinationId;
        this.buildingId = buildingId;
        this.entranceId = entranceId;
        this.handoverPointId = handoverPointId;
        this.reportCategory = reportCategory;
        this.description = description;
        this.reviewStatus = initialStatus;
        this.currentLatitude = currentLatitude;
        this.currentLongitude = currentLongitude;
        this.currentEntranceId = currentEntranceId;
        this.currentHandoverPointId = currentHandoverPointId;
        this.currentAccessNotes = currentAccessNotes;
        this.proposedLatitude = proposedLatitude;
        this.proposedLongitude = proposedLongitude;
        this.proposedEntranceId = proposedEntranceId;
        this.proposedHandoverPointId = proposedHandoverPointId;
        this.proposedAccessNotes = proposedAccessNotes;
        this.supportingMediaId = supportingMediaId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getReporterId() { return reporterId; }
    public String getReporterRole() { return reporterRole; }
    public UUID getTargetId() { return targetId; }
    public String getTargetEntityType() { return targetEntityType; }
    public UUID getDeliveryId() { return deliveryId; }
    public UUID getDestinationId() { return destinationId; }
    public UUID getBuildingId() { return buildingId; }
    public UUID getEntranceId() { return entranceId; }
    public UUID getHandoverPointId() { return handoverPointId; }
    public ReportCategory getReportCategory() { return reportCategory; }
    public String getDescription() { return description; }
    public FeedbackReviewStatus getReviewStatus() { return reviewStatus; }
    public String getReviewReason() { return reviewReason; }
    public UUID getReviewedBy() { return reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public Double getCurrentLatitude() { return currentLatitude; }
    public Double getCurrentLongitude() { return currentLongitude; }
    public UUID getCurrentEntranceId() { return currentEntranceId; }
    public UUID getCurrentHandoverPointId() { return currentHandoverPointId; }
    public String getCurrentAccessNotes() { return currentAccessNotes; }
    public Double getProposedLatitude() { return proposedLatitude; }
    public Double getProposedLongitude() { return proposedLongitude; }
    public UUID getProposedEntranceId() { return proposedEntranceId; }
    public UUID getProposedHandoverPointId() { return proposedHandoverPointId; }
    public String getProposedAccessNotes() { return proposedAccessNotes; }
    public UUID getSupportingMediaId() { return supportingMediaId; }
    public boolean isProposalApplied() { return proposalApplied; }
    public String getGeospatialSyncStatus() { return geospatialSyncStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void applyReviewDecision(
            FeedbackReviewStatus newStatus,
            String reason,
            UUID adminId,
            boolean applied,
            String syncStatus,
            Instant now
    ) {
        this.reviewStatus = newStatus;
        this.reviewReason = reason;
        this.reviewedBy = adminId;
        this.reviewedAt = now;
        this.proposalApplied = applied;
        this.geospatialSyncStatus = syncStatus;
        this.updatedAt = now;
    }

    public void overrideProposalValues(
            Double proposedLatitude,
            Double proposedLongitude,
            UUID proposedEntranceId,
            UUID proposedHandoverPointId,
            String proposedAccessNotes
    ) {
        if (proposedLatitude != null) this.proposedLatitude = proposedLatitude;
        if (proposedLongitude != null) this.proposedLongitude = proposedLongitude;
        if (proposedEntranceId != null) this.proposedEntranceId = proposedEntranceId;
        if (proposedHandoverPointId != null) this.proposedHandoverPointId = proposedHandoverPointId;
        if (proposedAccessNotes != null) this.proposedAccessNotes = proposedAccessNotes;
    }
}
