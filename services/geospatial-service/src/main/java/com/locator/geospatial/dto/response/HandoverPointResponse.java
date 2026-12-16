package com.locator.geospatial.dto.response;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.HandoverPointType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record HandoverPointResponse(
        UUID id,
        UUID buildingId,
        String name,
        HandoverPointType pointType,
        CoordinateDto coordinate,
        Map<String, Object> accessibilityMetadata,
        String navigationInstructions,
        VerificationStatus verificationStatus,
        double confidenceScore,
        Double distanceMeters,
        Instant lastVerifiedAt
) {
}
