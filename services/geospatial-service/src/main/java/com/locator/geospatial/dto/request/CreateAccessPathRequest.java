package com.locator.geospatial.dto.request;

import com.locator.common.domain.CoordinateDto;
import com.locator.geospatial.domain.model.PathType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CreateAccessPathRequest(
        @NotNull UUID buildingId,
        @NotNull UUID sourceNodeId,
        @NotNull UUID destinationNodeId,
        @NotNull @Size(min = 2) List<@Valid CoordinateDto> waypoints,
        @NotNull PathType pathType,
        Map<String, Object> accessibilityMetadata
) {
}
