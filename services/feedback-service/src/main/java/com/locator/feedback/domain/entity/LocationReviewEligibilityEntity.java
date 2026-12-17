package com.locator.feedback.domain.entity;

import com.locator.feedback.domain.model.ReviewEligibilityStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "location_review_eligibility")
public class LocationReviewEligibilityEntity {

    @Id
    @Column(name = "target_id")
    private UUID targetId;

    @Column(name = "target_entity_type", nullable = false)
    private String targetEntityType;

    @Column(name = "distinct_reporter_count", nullable = false)
    private int distinctReporterCount = 0;

    @Column(name = "total_report_count", nullable = false)
    private int totalReportCount = 0;

    @Column(name = "distinct_reporters_json", nullable = false, columnDefinition = "TEXT")
    private String distinctReportersJson = "[]";

    @Enumerated(EnumType.STRING)
    @Column(name = "eligibility_status", nullable = false)
    private ReviewEligibilityStatus eligibilityStatus = ReviewEligibilityStatus.UNDER_THRESHOLD;

    @Column(name = "window_start_at", nullable = false)
    private Instant windowStartAt;

    @Column(name = "last_reported_at", nullable = false)
    private Instant lastReportedAt;

    @Column(name = "flagged_at")
    private Instant flaggedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LocationReviewEligibilityEntity() {
    }

    public LocationReviewEligibilityEntity(UUID targetId, String targetEntityType, Instant now) {
        this.targetId = targetId;
        this.targetEntityType = targetEntityType;
        this.windowStartAt = now;
        this.lastReportedAt = now;
        this.updatedAt = now;
    }

    public UUID getTargetId() { return targetId; }
    public String getTargetEntityType() { return targetEntityType; }
    public int getDistinctReporterCount() { return distinctReporterCount; }
    public int getTotalReportCount() { return totalReportCount; }
    public String getDistinctReportersJson() { return distinctReportersJson; }
    public ReviewEligibilityStatus getEligibilityStatus() { return eligibilityStatus; }
    public Instant getWindowStartAt() { return windowStartAt; }
    public Instant getLastReportedAt() { return lastReportedAt; }
    public Instant getFlaggedAt() { return flaggedAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void updateCounts(
            int distinctReporterCount,
            int totalReportCount,
            String distinctReportersJson,
            ReviewEligibilityStatus eligibilityStatus,
            Instant windowStartAt,
            Instant lastReportedAt,
            Instant flaggedAt,
            Instant updatedAt
    ) {
        this.distinctReporterCount = distinctReporterCount;
        this.totalReportCount = totalReportCount;
        this.distinctReportersJson = distinctReportersJson;
        this.eligibilityStatus = eligibilityStatus;
        this.windowStartAt = windowStartAt;
        this.lastReportedAt = lastReportedAt;
        this.flaggedAt = flaggedAt;
        this.updatedAt = updatedAt;
    }
}
