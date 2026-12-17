package com.locator.feedback.dto;

import com.locator.feedback.domain.model.FeedbackReviewStatus;
import com.locator.feedback.domain.model.ReportCategory;
import com.locator.feedback.domain.model.ReviewEligibilityStatus;

import java.time.Instant;
import java.util.UUID;

public record FeedbackReportResponse(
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
        FeedbackReviewStatus reviewStatus,
        String reviewReason,
        UUID reviewedBy,
        Instant reviewedAt,
        LocationCorrectionProposalDto correctionProposal,
        boolean proposalApplied,
        String geospatialSyncStatus,
        ReviewEligibilityStatus targetEligibilityStatus,
        int corroboratingReporterCount,
        Instant createdAt,
        Instant updatedAt
) {
}
