package com.locator.handover.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Matches shared/event-schemas/handover-point-recommended.v1.schema.json (additionalProperties: false).
 */
public record HandoverPointRecommendedPayload(
        UUID destinationId,
        UUID deliveryId,
        UUID recommendedHandoverPointId,
        double score,
        int candidateCount,
        boolean customerPreferenceOverridden,
        String overrideReason,
        Instant recommendedAt
) {
}
