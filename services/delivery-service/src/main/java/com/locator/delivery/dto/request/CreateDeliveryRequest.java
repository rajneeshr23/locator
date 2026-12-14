package com.locator.delivery.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateDeliveryRequest(
        @NotNull UUID customerId,
        UUID deliveryPartnerId,
        @NotNull UUID destinationId,
        UUID selectedHandoverPointId
) {
}
