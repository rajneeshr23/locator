package com.locator.communication.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateConversationRequest(
        @NotNull UUID deliveryId,
        @NotNull UUID customerId,
        @NotNull UUID deliveryPartnerId,
        String customerLanguage,
        String partnerLanguage
) {
}
