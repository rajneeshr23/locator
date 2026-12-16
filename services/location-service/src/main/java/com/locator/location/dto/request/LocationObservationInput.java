package com.locator.location.dto.request;

import com.locator.location.domain.model.LocationSource;
import com.locator.location.dto.CoordinateDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;

public record LocationObservationInput(
        @NotNull(message = "coordinate is required")
        @Valid
        CoordinateDto coordinate,
        @PositiveOrZero(message = "speedMps must be >= 0")
        Double speedMps,
        @DecimalMin(value = "0.0", message = "bearingDegrees must be between 0 and 360")
        @DecimalMax(value = "360.0", message = "bearingDegrees must be between 0 and 360")
        Double bearingDegrees,
        LocationSource source,
        @PositiveOrZero(message = "stepCountDelta must be >= 0")
        Integer stepCountDelta,
        @NotNull(message = "recordedAt is required")
        Instant recordedAt
) {
}
