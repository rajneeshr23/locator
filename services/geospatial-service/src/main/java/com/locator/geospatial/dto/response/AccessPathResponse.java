package com.locator.geospatial.dto.response;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.PathType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record AccessPathResponse(
        UUID id,
        UUID buildingId,
        UUID sourceNodeId,
        UUID destinationNodeId,
        List<CoordinateDto> waypoints,
        PathType pathType,
        Map<String, Object> accessibilityMetadata,
        VerificationStatus verificationStatus
) {
}
