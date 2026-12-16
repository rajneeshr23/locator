package com.locator.geospatial.dto.request;

import com.locator.common.domain.CoordinateDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record GeofenceCheckRequest(
        @NotNull UUID buildingId,
        @NotNull @Valid CoordinateDto coordinate,
        @Positive Double radiusMeters
) {
}
