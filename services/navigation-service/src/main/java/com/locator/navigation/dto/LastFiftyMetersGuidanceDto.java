package com.locator.navigation.dto;

import java.util.List;

public record LastFiftyMetersGuidanceDto(
        String buildingName,
        String tower,
        String floor,
        String flatNumber,
        String entranceName,
        String entranceVerificationStatus,
        String handoverPointName,
        String handoverInstructions,
        List<String> accessPathInstructions,
        String landmarkNotes
) {
}
