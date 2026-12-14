package com.locator.delivery.domain.event;

import java.time.Instant;
import java.util.UUID;

public record DeliveryAssignedPayload(
        UUID deliveryId,
        UUID customerId,
        UUID deliveryPartnerId,
        UUID destinationId,
        UUID selectedHandoverPointId,
        Instant assignedAt
) {
}
