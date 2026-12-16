package com.locator.navigation.dto;

import java.util.List;

public record RouteAlternativeDto(
        int alternativeIndex,
        String summary,
        double distanceMeters,
        long durationSeconds,
        String encodedPolyline,
        List<ManeuverStepDto> steps
) {
}
