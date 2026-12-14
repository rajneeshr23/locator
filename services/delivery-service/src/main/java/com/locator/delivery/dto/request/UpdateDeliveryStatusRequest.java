package com.locator.delivery.dto.request;

import com.locator.delivery.domain.model.DeliveryStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateDeliveryStatusRequest(
        @NotNull DeliveryStatus status,
        @Size(max = 300) String notes
) {
}
