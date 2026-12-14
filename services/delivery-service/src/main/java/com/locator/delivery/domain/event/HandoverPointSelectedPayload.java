package com.locator.delivery.domain.event;

import java.time.Instant;
import java.util.UUID;

public record HandoverPointSelectedPayload(
        UUID deliveryId,
        UUID destinationId,
        UUID handoverPointId,
        UUID selectedByUserId,
        boolean overrideCustomerPreference,
        Instant selectedAt
) {
}
