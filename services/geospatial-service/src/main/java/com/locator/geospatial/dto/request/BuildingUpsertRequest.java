package com.locator.geospatial.dto.request;

import com.locator.common.domain.CoordinateDto;
import com.locator.geospatial.domain.model.BuildingCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BuildingUpsertRequest(
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Size(max = 500) String address,
        @NotNull BuildingCategory category,
        @NotNull @Valid CoordinateDto centroid,
        String boundaryPolygonGeoJson
) {
}
