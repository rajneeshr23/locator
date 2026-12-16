package com.locator.geospatial.dto.request;

import com.locator.common.domain.CoordinateDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateLandmarkRequest(
        @NotNull UUID buildingId,
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Size(max = 64) String landmarkType,
        @Size(max = 500) String description,
        @NotNull @Valid CoordinateDto coordinate
) {
}
