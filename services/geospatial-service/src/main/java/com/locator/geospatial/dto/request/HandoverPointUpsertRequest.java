package com.locator.geospatial.dto.request;

import com.locator.common.domain.CoordinateDto;
import com.locator.geospatial.domain.model.HandoverPointType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.UUID;

public record HandoverPointUpsertRequest(
        @NotNull UUID buildingId,
        @NotBlank @Size(max = 120) String name,
        @NotNull HandoverPointType pointType,
        @NotNull @Valid CoordinateDto coordinate,
        Map<String, Object> accessibilityMetadata,
        @Size(max = 500) String navigationInstructions
) {
}
