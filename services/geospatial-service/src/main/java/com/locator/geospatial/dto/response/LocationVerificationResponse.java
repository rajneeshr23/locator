package com.locator.geospatial.dto.response;

import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.GeospatialEntityType;

import java.time.Instant;
import java.util.UUID;

public record LocationVerificationResponse(
        UUID id,
        GeospatialEntityType entityType,
        UUID entityId,
        VerificationStatus previousStatus,
        VerificationStatus newStatus,
        UUID verifiedBy,
        String reason,
        Instant createdAt
) {
}
