package com.locator.geospatial.dto.response;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.BuildingCategory;

import java.time.Instant;
import java.util.UUID;

public record BuildingResponse(
        UUID id,
        String name,
        String address,
        BuildingCategory category,
        CoordinateDto centroid,
        VerificationStatus verificationStatus,
        Instant createdAt,
        Instant updatedAt
) {
}
