package com.locator.feedback.dto;

import com.locator.feedback.domain.model.ReviewEligibilityStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record LocationFeedbackSummaryResponse(
        UUID targetId,
        String targetEntityType,
        int distinctReporterCount,
        int totalReportCount,
        ReviewEligibilityStatus eligibilityStatus,
        Instant windowStartAt,
        Instant lastReportedAt,
        Instant flaggedAt,
        List<FeedbackReportResponse> recentReports
) {
}
