package com.locator.delivery.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignDeliveryPartnerRequest(
        @NotNull UUID deliveryPartnerId,
        UUID selectedHandoverPointId
) {
}
