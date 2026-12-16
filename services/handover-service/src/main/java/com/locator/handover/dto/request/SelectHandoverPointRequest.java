package com.locator.handover.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SelectHandoverPointRequest(
        @NotNull(message = "deliveryId is required")
        UUID deliveryId,
        UUID destinationId,
        @NotNull(message = "handoverPointId is required")
        UUID handoverPointId,
        boolean overrideCustomerPreference,
        @Size(max = 300, message = "reason must be 300 characters or fewer")
        String reason
) {
}
