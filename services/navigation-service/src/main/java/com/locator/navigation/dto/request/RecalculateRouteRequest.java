package com.locator.navigation.dto.request;

import com.locator.navigation.dto.CoordinateDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record RecalculateRouteRequest(
        @NotNull(message = "currentLocation is required")
        @Valid
        CoordinateDto currentLocation,
        UUID targetEntranceId,
        UUID targetHandoverPointId,
        @Size(max = 200, message = "reason must be 200 characters or fewer")
        String reason,
        boolean includeAlternatives
) {
}
