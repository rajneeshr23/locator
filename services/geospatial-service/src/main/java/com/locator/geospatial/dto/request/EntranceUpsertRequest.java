package com.locator.geospatial.dto.request;

import com.locator.common.domain.CoordinateDto;
import com.locator.geospatial.domain.model.EntranceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.UUID;

public record EntranceUpsertRequest(
        @NotNull UUID buildingId,
        @NotBlank @Size(max = 120) String name,
        @NotNull EntranceType entranceType,
        @NotNull @Valid CoordinateDto coordinate,
        Map<String, Object> accessibilityMetadata,
        Map<String, Object> accessRestrictions
) {
}
