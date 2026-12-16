package com.locator.geospatial.dto.response;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;

import java.util.UUID;

public record LandmarkResponse(
        UUID id,
        UUID buildingId,
        String name,
        String landmarkType,
        String description,
        CoordinateDto coordinate,
        VerificationStatus verificationStatus
) {
}
