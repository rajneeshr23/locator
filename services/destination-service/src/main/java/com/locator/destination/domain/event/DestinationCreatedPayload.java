package com.locator.destination.domain.event;

import java.time.Instant;
import java.util.UUID;

public record DestinationCreatedPayload(
        UUID destinationId,
        UUID customerId,
        UUID buildingId,
        UUID preferredEntranceId,
        UUID preferredHandoverPointId,
        double latitude,
        double longitude,
        Instant createdAt
) {
}
