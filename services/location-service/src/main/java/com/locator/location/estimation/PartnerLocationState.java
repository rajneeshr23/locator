package com.locator.location.estimation;

import com.locator.location.domain.model.EstimationMode;
import com.locator.location.domain.model.LocationSource;

import java.time.Instant;
import java.util.UUID;

public record PartnerLocationState(
        UUID deliveryId,
        UUID partnerId,
        double rawLatitude,
        double rawLongitude,
        double rawAccuracyMeters,
        double estimatedLatitude,
        double estimatedLongitude,
        double estimatedAccuracyMeters,
        double varianceNorthM2,
        double varianceEastM2,
        double velocityNorthMps,
        double velocityEastMps,
        Double speedMps,
        Double bearingDegrees,
        double confidenceScore,
        LocationSource source,
        EstimationMode estimationMode,
        boolean poorAccuracy,
        Instant deadReckoningStartedAt,
        Instant lastGnssRecordedAt,
        Instant lastSampledAt,
        Double lastSampledLat,
        Double lastSampledLon,
        EstimationMode lastSampledMode,
        Instant recordedAt,
        Instant updatedAt,
        String estimationNote
) {
}
