package com.locator.feedback.dto;

import java.time.Instant;
import java.util.UUID;

public record FeedbackAuditEntryResponse(
        UUID id,
        UUID reportId,
        UUID targetId,
        UUID actorId,
        String actorRole,
        String previousStatus,
        String newStatus,
        String changedFieldsJson,
        String reason,
        String correlationId,
        Instant createdAt
) {
}
