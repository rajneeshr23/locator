package com.locator.media.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Schema-aligned payload for shared/event-schemas/reference-image-uploaded.v1.schema.json.
 */
public record ReferenceImageUploadedPayload(
        UUID imageId,
        UUID ownerId,
        UUID destinationId,
        UUID entranceId,
        UUID handoverPointId,
        String storageKey,
        String contentType,
        Instant uploadedAt
) {
}
