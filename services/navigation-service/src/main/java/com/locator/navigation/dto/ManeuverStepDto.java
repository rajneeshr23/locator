package com.locator.navigation.dto;

public record ManeuverStepDto(
        String instruction,
        double distanceMeters,
        long durationSeconds,
        String maneuverType,
        String maneuverModifier,
        String streetName,
        CoordinateDto location
) {
}
