package com.locator.location.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record CorridorSegmentDto(
        String label,
        @NotNull @Valid CoordinateDto start,
        @NotNull @Valid CoordinateDto end
) {
}
