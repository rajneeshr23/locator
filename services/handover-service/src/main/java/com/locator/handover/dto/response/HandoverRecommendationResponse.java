package com.locator.handover.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record HandoverRecommendationResponse(
        UUID recommendationId,
        UUID deliveryId,
        UUID destinationId,
        UUID recommendedHandoverPointId,
        boolean customerPreferenceOverridden,
        String overrideReason,
        List<RankedHandoverCandidateDto> candidates,
        List<ExcludedCandidateDto> excludedCandidates,
        Instant generatedAt
) {
}
