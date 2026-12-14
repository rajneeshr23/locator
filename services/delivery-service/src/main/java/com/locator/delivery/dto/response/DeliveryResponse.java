package com.locator.delivery.dto.response;

import com.locator.delivery.domain.model.DeliveryStatus;

import java.time.Instant;
import java.util.UUID;

public record DeliveryResponse(
        UUID id,
        UUID customerId,
        UUID deliveryPartnerId,
        UUID destinationId,
        UUID selectedHandoverPointId,
        DeliveryStatus status,
        Instant createdAt,
        Instant completedAt
) {
}
