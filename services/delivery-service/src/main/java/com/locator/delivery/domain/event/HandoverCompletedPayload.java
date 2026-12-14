package com.locator.delivery.domain.event;

import java.time.Instant;
import java.util.UUID;

public record HandoverCompletedPayload(
        UUID deliveryId,
        UUID destinationId,
        UUID deliveryPartnerId,
        UUID handoverPointId,
        boolean confirmedManually,
        Instant completedAt
) {
}
