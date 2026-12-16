package com.locator.location.dto.response;

import com.locator.location.domain.model.EstimationMode;
import com.locator.location.domain.model.LocationSource;
import com.locator.location.dto.CoordinateDto;

import java.time.Instant;
import java.util.UUID;

public record LocationEstimateResponse(
        UUID deliveryId,
        UUID deliveryPartnerId,
        CoordinateDto rawCoordinate,
        CoordinateDto estimatedCoordinate,
        double confidenceScore,
        LocationSource source,
        EstimationMode estimationMode,
        Double speedMps,
        Double bearingDegrees,
        boolean poorAccuracy,
        boolean sampledToHistory,
        String estimationNote,
        Instant recordedAt,
        Instant updatedAt
) {
}
