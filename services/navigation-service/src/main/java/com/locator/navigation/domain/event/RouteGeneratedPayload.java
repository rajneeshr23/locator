package com.locator.navigation.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Matches shared/event-schemas/route-generated.v1.schema.json (additionalProperties: false).
 */
public record RouteGeneratedPayload(
        UUID routeId,
        UUID deliveryId,
        UUID targetEntranceId,
        UUID targetHandoverPointId,
        String provider,
        double distanceMeters,
        long durationSeconds,
        Instant generatedAt
) {
}
