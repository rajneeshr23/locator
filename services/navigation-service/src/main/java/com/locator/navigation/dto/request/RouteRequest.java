package com.locator.navigation.dto.request;

import com.locator.navigation.domain.model.TravelProfile;
import com.locator.navigation.dto.CoordinateDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record RouteRequest(
        @NotNull(message = "deliveryId is required")
        UUID deliveryId,
        @NotNull(message = "origin coordinate is required")
        @Valid
        CoordinateDto origin,
        @Valid
        CoordinateDto destination,
        UUID destinationId,
        UUID targetEntranceId,
        UUID targetHandoverPointId,
        TravelProfile profile,
        boolean includeAlternatives
) {
}
