package com.locator.handover.dto.response;

import java.time.Instant;
import java.util.UUID;

public record SelectHandoverPointResponse(
        UUID selectionId,
        UUID deliveryId,
        UUID destinationId,
        UUID handoverPointId,
        boolean overrideCustomerPreference,
        String reason,
        Instant selectedAt
) {
}
