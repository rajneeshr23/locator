package com.locator.handover.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Matches shared/event-schemas/handover-point-selected.v1.schema.json (additionalProperties: false).
 */
public record HandoverPointSelectedPayload(
        UUID deliveryId,
        UUID destinationId,
        UUID handoverPointId,
        UUID selectedByUserId,
        boolean overrideCustomerPreference,
        Instant selectedAt
) {
}
