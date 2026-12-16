package com.locator.location.domain.event;

import com.locator.location.domain.model.LocationSource;

import java.time.Instant;
import java.util.UUID;

/**
 * Matches shared/event-schemas/delivery-partner-location-updated.v1.schema.json (additionalProperties: false).
 */
public record DeliveryPartnerLocationUpdatedPayload(
        UUID deliveryId,
        UUID deliveryPartnerId,
        double latitude,
        double longitude,
        double accuracyMeters,
        double confidenceScore,
        Double speedMps,
        Double bearingDegrees,
        LocationSource source,
        Instant recordedAt
) {
}
