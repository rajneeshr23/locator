package com.locator.handover.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "handover_feedback_signals")
public class HandoverFeedbackSignalEntity {

    @Id
    @Column(name = "point_id")
    private UUID pointId;

    @Column(name = "successful_handover_count", nullable = false)
    private int successfulHandoverCount;

    @Column(name = "incorrect_report_count", nullable = false)
    private int incorrectReportCount;

    @Column(name = "last_event_at", nullable = false)
    private Instant lastEventAt;

    protected HandoverFeedbackSignalEntity() {
    }

    public HandoverFeedbackSignalEntity(UUID pointId, Instant eventAt) {
        this.pointId = pointId;
        this.successfulHandoverCount = 0;
        this.incorrectReportCount = 0;
        this.lastEventAt = eventAt;
    }

    public UUID getPointId() { return pointId; }
    public int getSuccessfulHandoverCount() { return successfulHandoverCount; }
    public int getIncorrectReportCount() { return incorrectReportCount; }
    public Instant getLastEventAt() { return lastEventAt; }

    public void incrementSuccessful(Instant when) {
        this.successfulHandoverCount += 1;
        this.lastEventAt = when;
    }

    public void incrementIncorrect(Instant when) {
        this.incorrectReportCount += 1;
        this.lastEventAt = when;
    }
}
