package com.locator.navigation.dto.response;

import com.locator.navigation.domain.model.TravelProfile;
import com.locator.navigation.dto.CoordinateDto;
import com.locator.navigation.dto.LastFiftyMetersGuidanceDto;
import com.locator.navigation.dto.ManeuverStepDto;
import com.locator.navigation.dto.RouteAlternativeDto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RouteResponse(
        UUID id,
        UUID deliveryId,
        UUID destinationId,
        UUID targetEntranceId,
        UUID targetHandoverPointId,
        String provider,
        TravelProfile profile,
        CoordinateDto origin,
        CoordinateDto destination,
        double distanceMeters,
        long durationSeconds,
        String encodedPolyline,
        List<String> instructions,
        List<ManeuverStepDto> steps,
        List<RouteAlternativeDto> alternatives,
        LastFiftyMetersGuidanceDto lastFiftyMetersGuidance,
        boolean active,
        UUID recalculatedFromRouteId,
        String recalculationReason,
        Instant createdAt
) {
}
