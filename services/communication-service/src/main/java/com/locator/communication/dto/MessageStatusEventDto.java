package com.locator.communication.dto;

import java.time.Instant;
import java.util.UUID;

public record MessageStatusEventDto(
        UUID messageId,
        UUID conversationId,
        UUID deliveryId,
        String deliveryStatus,
        Instant deliveredAt,
        Instant readAt,
        Instant updatedAt
) {
}
