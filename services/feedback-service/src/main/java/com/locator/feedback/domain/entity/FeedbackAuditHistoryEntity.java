package com.locator.feedback.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "feedback_audit_history")
public class FeedbackAuditHistoryEntity {

    @Id
    private UUID id;

    @Column(name = "report_id", nullable = false)
    private UUID reportId;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "actor_role", nullable = false)
    private String actorRole;

    @Column(name = "previous_status")
    private String previousStatus;

    @Column(name = "new_status", nullable = false)
    private String newStatus;

    @Column(name = "changed_fields_json", nullable = false, columnDefinition = "TEXT")
    private String changedFieldsJson;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "correlation_id", nullable = false)
    private String correlationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected FeedbackAuditHistoryEntity() {
    }

    public FeedbackAuditHistoryEntity(
            UUID id,
            UUID reportId,
            UUID targetId,
            UUID actorId,
            String actorRole,
            String previousStatus,
            String newStatus,
            String changedFieldsJson,
            String reason,
            String correlationId,
            Instant createdAt
    ) {
        this.id = id;
        this.reportId = reportId;
        this.targetId = targetId;
        this.actorId = actorId;
        this.actorRole = actorRole;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.changedFieldsJson = changedFieldsJson;
        this.reason = reason;
        this.correlationId = correlationId;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getReportId() { return reportId; }
    public UUID getTargetId() { return targetId; }
    public UUID getActorId() { return actorId; }
    public String getActorRole() { return actorRole; }
    public String getPreviousStatus() { return previousStatus; }
    public String getNewStatus() { return newStatus; }
    public String getChangedFieldsJson() { return changedFieldsJson; }
    public String getReason() { return reason; }
    public String getCorrelationId() { return correlationId; }
    public Instant getCreatedAt() { return createdAt; }
}
