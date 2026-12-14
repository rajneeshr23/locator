package com.locator.delivery.dto.request;

import java.util.UUID;

public record CompleteDeliveryRequest(
        UUID handoverPointId,
        Boolean confirmedManually
) {
}
