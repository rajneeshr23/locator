package com.locator.delivery.dto.response;

import java.util.UUID;

/**
 * Projection of destination metadata fetched over HTTP from destination-service.
 */
public record DestinationSummary(
        UUID id,
        UUID customerId,
        UUID preferredEntranceId,
        UUID preferredHandoverPointId
) {
}
