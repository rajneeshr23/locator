package com.locator.communication.dto;

import java.time.Instant;
import java.util.UUID;

public record ConversationResponse(
        UUID id,
        UUID deliveryId,
        UUID customerId,
        UUID deliveryPartnerId,
        String customerLanguage,
        String partnerLanguage,
        String status,
        Instant createdAt,
        Instant updatedAt
) {
}
