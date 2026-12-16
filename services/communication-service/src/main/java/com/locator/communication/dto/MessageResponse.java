package com.locator.communication.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MessageResponse(
        UUID id,
        UUID conversationId,
        UUID deliveryId,
        UUID senderId,
        String senderRole,
        String originalText,
        String sourceLanguage,
        String translatedText,
        String targetLanguage,
        String translationStatus,
        String translationProvider,
        List<String> preservedEntities,
        String templateKey,
        String deliveryStatus,
        Instant deliveredAt,
        Instant readAt,
        Instant createdAt
) {
}
