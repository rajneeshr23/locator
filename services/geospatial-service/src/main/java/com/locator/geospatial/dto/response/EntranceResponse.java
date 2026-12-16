package com.locator.geospatial.dto.response;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.EntranceType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record EntranceResponse(
        UUID id,
        UUID buildingId,
        String name,
        EntranceType entranceType,
        CoordinateDto coordinate,
        Map<String, Object> accessibilityMetadata,
        Map<String, Object> accessRestrictions,
        VerificationStatus verificationStatus,
        double confidenceScore,
        Double distanceMeters,
        Instant lastVerifiedAt
) {
}
