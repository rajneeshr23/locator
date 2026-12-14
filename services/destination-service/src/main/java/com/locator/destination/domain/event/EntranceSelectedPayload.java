package com.locator.destination.domain.event;

import java.time.Instant;
import java.util.UUID;

public record EntranceSelectedPayload(
        UUID destinationId,
        UUID entranceId,
        UUID buildingId,
        UUID selectedByUserId,
        Instant selectedAt
) {
}
