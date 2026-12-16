package com.locator.location.estimation;

import com.locator.common.error.LocatorException;
import com.locator.location.config.LocationProperties;
import com.locator.location.domain.model.EstimationMode;
import com.locator.location.domain.model.LocationSource;
import com.locator.location.dto.CorridorSegmentDto;
import com.locator.location.dto.request.LocationObservationInput;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Combines observation sanity validation, 2D Kalman smoothing, lightweight corridor snapping,
 * and time-bounded dead reckoning with rapid confidence decay.
 */
@Component
public class LocationEstimationPipeline {

    private static final double PROCESS_VARIANCE_PER_SECOND = 1.6;
    private static final double DEFAULT_STRIDE_METERS = 0.72;
    private static final double MAX_DR_SPEED_MPS = 6.0;

    private final LocationProperties properties;

    public LocationEstimationPipeline(LocationProperties properties) {
        this.properties = properties;
    }

    public PartnerLocationState processObservation(
            UUID deliveryId,
            UUID partnerId,
            LocationObservationInput input,
            PartnerLocationState prior,
            List<CorridorSegmentDto> corridorSegments,
            Instant now
    ) {
        validateObservation(input, prior, now);

        double rawLat = input.coordinate().latitude();
        double rawLon = input.coordinate().longitude();
        double accuracy = input.coordinate().accuracyMeters() != null ? input.coordinate().accuracyMeters() : 15.0;
        LocationSource requestedSource = input.source() != null ? input.source() : LocationSource.FUSED;
        boolean poorAccuracy = accuracy > properties.poorAccuracyThresholdMeters();

        boolean useDeadReckoning = canUseDeadReckoning(input, accuracy, requestedSource, prior);
        if (useDeadReckoning) {
            return applyDeadReckoning(deliveryId, partnerId, input, prior, now, rawLat, rawLon, accuracy, poorAccuracy);
        }

        return applyKalmanAndCorridorSnap(
                deliveryId,
                partnerId,
                input,
                prior,
                corridorSegments,
                now,
                rawLat,
                rawLon,
                accuracy,
                requestedSource,
                poorAccuracy
        );
    }

    public void validateObservation(LocationObservationInput input, PartnerLocationState prior, Instant now) {
        double lat = input.coordinate().latitude();
        double lon = input.coordinate().longitude();
        if (!Double.isFinite(lat) || lat < -90.0 || lat > 90.0) {
            throw LocatorException.badRequest("LOCATION_INVALID_LATITUDE", "Latitude must be finite and within [-90, 90]");
        }
        if (!Double.isFinite(lon) || lon < -180.0 || lon > 180.0) {
            throw LocatorException.badRequest("LOCATION_INVALID_LONGITUDE", "Longitude must be finite and within [-180, 180]");
        }

        Double accuracy = input.coordinate().accuracyMeters();
        if (accuracy != null && (!Double.isFinite(accuracy) || accuracy < 0.0 || accuracy > properties.maxAcceptedAccuracyMeters())) {
            throw LocatorException.badRequest(
                    "LOCATION_UNUSABLE_ACCURACY",
                    "Reported accuracyMeters exceeds accepted maximum (" + properties.maxAcceptedAccuracyMeters() + "m)"
            );
        }

        Instant recordedAt = input.recordedAt();
        if (recordedAt.isAfter(now.plusSeconds(properties.maxFutureSkewSeconds()))) {
            throw LocatorException.badRequest("LOCATION_FUTURE_TIMESTAMP", "Observation timestamp exceeds allowed future skew");
        }
        if (recordedAt.isBefore(now.minusSeconds(properties.maxObservationAgeSeconds()))) {
            throw LocatorException.badRequest("LOCATION_STALE_TIMESTAMP", "Observation timestamp is stale beyond maximum allowed age");
        }
        if (prior != null && recordedAt.isBefore(prior.recordedAt().minusSeconds(5))) {
            throw LocatorException.badRequest("LOCATION_OUT_OF_ORDER_TIMESTAMP", "Observation timestamp predates latest tracked update");
        }
    }

    private boolean canUseDeadReckoning(
            LocationObservationInput input,
            double accuracy,
            LocationSource requestedSource,
            PartnerLocationState prior
    ) {
        if (prior == null) {
            return false;
        }
        boolean degradedGnss = accuracy > properties.gnssDegradedAccuracyMeters();
        if (requestedSource != LocationSource.DEAD_RECKONING && !degradedGnss) {
            return false;
        }
        Instant drOrigin = prior.deadReckoningStartedAt() != null
                ? prior.deadReckoningStartedAt()
                : prior.recordedAt();
        long elapsedDrSeconds = Math.max(0L, Duration.between(drOrigin, input.recordedAt()).getSeconds());
        return elapsedDrSeconds <= properties.maxDeadReckoningSeconds() + 30L;
    }

    private PartnerLocationState applyKalmanAndCorridorSnap(
            UUID deliveryId,
            UUID partnerId,
            LocationObservationInput input,
            PartnerLocationState prior,
            List<CorridorSegmentDto> corridorSegments,
            Instant now,
            double rawLat,
            double rawLon,
            double accuracy,
            LocationSource requestedSource,
            boolean poorAccuracy
    ) {
        double estLat;
        double estLon;
        double varNorth;
        double varEast;
        double velNorth = 0.0;
        double velEast = 0.0;

        double measurementVar = Math.max(9.0, accuracy * accuracy * (poorAccuracy ? 2.5 : 1.0));

        if (prior == null) {
            estLat = rawLat;
            estLon = rawLon;
            varNorth = measurementVar;
            varEast = measurementVar;
            if (input.speedMps() != null && input.bearingDegrees() != null) {
                double rad = Math.toRadians(input.bearingDegrees());
                velNorth = input.speedMps() * Math.cos(rad);
                velEast = input.speedMps() * Math.sin(rad);
            }
        } else {
            double dt = Math.max(0.0, Duration.between(prior.recordedAt(), input.recordedAt()).toMillis() / 1000.0);
            double effectiveDt = dt <= 60.0 ? dt : 0.0;

            double predNorthM = effectiveDt * prior.velocityNorthMps();
            double predEastM = effectiveDt * prior.velocityEastMps();
            double[] predicted = GeoMath.offsetLatLon(
                    prior.estimatedLatitude(),
                    prior.estimatedLongitude(),
                    predNorthM,
                    predEastM
            );

            double measNorthM = GeoMath.toNorthMeters(predicted[0], rawLat);
            double measEastM = GeoMath.toEastMeters(predicted[0], predicted[1], rawLon);

            double pNorth = prior.varianceNorthM2() + PROCESS_VARIANCE_PER_SECOND * Math.max(1.0, dt);
            double pEast = prior.varianceEastM2() + PROCESS_VARIANCE_PER_SECOND * Math.max(1.0, dt);

            double gainNorth = pNorth / (pNorth + measurementVar);
            double gainEast = pEast / (pEast + measurementVar);

            double corrNorthM = gainNorth * measNorthM;
            double corrEastM = gainEast * measEastM;
            double[] updated = GeoMath.offsetLatLon(predicted[0], predicted[1], corrNorthM, corrEastM);

            estLat = updated[0];
            estLon = updated[1];
            varNorth = (1.0 - gainNorth) * pNorth;
            varEast = (1.0 - gainEast) * pEast;

            if (dt > 0.2 && dt <= 60.0) {
                double totalDisplacementN = GeoMath.toNorthMeters(prior.estimatedLatitude(), estLat);
                double totalDisplacementE = GeoMath.toEastMeters(prior.estimatedLatitude(), prior.estimatedLongitude(), estLon);
                double instVN = totalDisplacementN / dt;
                double instVE = totalDisplacementE / dt;
                velNorth = 0.6 * prior.velocityNorthMps() + 0.4 * Math.max(-25.0, Math.min(25.0, instVN));
                velEast = 0.6 * prior.velocityEastMps() + 0.4 * Math.max(-25.0, Math.min(25.0, instVE));
            }
        }

        double estAccuracy = Math.max(4.0, Math.sqrt((varNorth + varEast) / 2.0));
        EstimationMode mode = EstimationMode.GPS_FILTERED;
        LocationSource outputSource = requestedSource == LocationSource.DEAD_RECKONING
                ? LocationSource.FUSED
                : requestedSource;
        String note = poorAccuracy
                ? "Smoothed with reduced Kalman weight due to poor GPS accuracy (" + Math.round(accuracy) + "m)."
                : "2D Kalman-filtered coordinate.";

        double baseConfidence = computeGnssConfidence(estAccuracy, poorAccuracy);

        CorridorSnapMatch snapped = findBestCorridorSnap(estLat, estLon, corridorSegments);
        if (snapped != null) {
            double blend = 0.85;
            estLat = estLat + blend * (snapped.latitude() - estLat);
            estLon = estLon + blend * (snapped.longitude() - estLon);
            mode = EstimationMode.MAP_MATCHED;
            outputSource = LocationSource.MAP_MATCHED;
            estAccuracy = Math.min(estAccuracy, Math.max(4.0, snapped.distanceMeters()));
            baseConfidence = Math.min(0.96, Math.max(baseConfidence, 0.86));
            note = "Snapped onto corridor '" + snapped.label() + "' (offset " + String.format("%.1f", snapped.distanceMeters()) + "m).";
        }

        Double speedMps = input.speedMps() != null
                ? input.speedMps()
                : round2(Math.hypot(velNorth, velEast));
        Double bearing = input.bearingDegrees() != null
                ? input.bearingDegrees()
                : computeBearing(velNorth, velEast, prior != null ? prior.bearingDegrees() : null);

        return new PartnerLocationState(
                deliveryId,
                partnerId,
                rawLat,
                rawLon,
                accuracy,
                estLat,
                estLon,
                round2(estAccuracy),
                varNorth,
                varEast,
                velNorth,
                velEast,
                speedMps,
                bearing,
                round3(baseConfidence),
                outputSource,
                mode,
                poorAccuracy,
                null,
                input.recordedAt(),
                prior != null ? prior.lastSampledAt() : null,
                prior != null ? prior.lastSampledLat() : null,
                prior != null ? prior.lastSampledLon() : null,
                prior != null ? prior.lastSampledMode() : null,
                input.recordedAt(),
                now,
                note
        );
    }

    private PartnerLocationState applyDeadReckoning(
            UUID deliveryId,
            UUID partnerId,
            LocationObservationInput input,
            PartnerLocationState prior,
            Instant now,
            double rawLat,
            double rawLon,
            double accuracy,
            boolean poorAccuracy
    ) {
        Instant drStart = prior.deadReckoningStartedAt() != null
                ? prior.deadReckoningStartedAt()
                : prior.recordedAt();
        double dt = Math.max(0.0, Duration.between(prior.recordedAt(), input.recordedAt()).toMillis() / 1000.0);
        double totalDrSeconds = Math.max(0.0, Duration.between(drStart, input.recordedAt()).toMillis() / 1000.0);

        double speed = input.speedMps() != null
                ? Math.min(MAX_DR_SPEED_MPS, input.speedMps())
                : (prior.speedMps() != null ? Math.min(MAX_DR_SPEED_MPS, prior.speedMps()) : 1.1);
        Double bearing = input.bearingDegrees() != null ? input.bearingDegrees() : prior.bearingDegrees();

        double estLat = prior.estimatedLatitude();
        double estLon = prior.estimatedLongitude();
        double decayedConfidence;
        String note;

        if (totalDrSeconds > properties.maxDeadReckoningSeconds()) {
            // Bounded limit reached: stop extrapolating blindly and decay confidence to minimum floor.
            decayedConfidence = 0.12;
            note = "Bounded dead-reckoning window (" + properties.maxDeadReckoningSeconds()
                    + "s) exceeded; awaiting fresh GNSS lock (indoor drift not guaranteed).";
        } else {
            double stepDist = input.stepCountDelta() != null && input.stepCountDelta() > 0
                    ? input.stepCountDelta() * DEFAULT_STRIDE_METERS
                    : speed * Math.min(dt, 10.0);
            stepDist = Math.min(stepDist, 15.0);

            if (bearing != null && stepDist > 0.0) {
                double rad = Math.toRadians(bearing);
                double dN = stepDist * Math.cos(rad);
                double dE = stepDist * Math.sin(rad);
                double[] candidate = GeoMath.offsetLatLon(estLat, estLon, dN, dE);
                Instant gnssAnchorTime = prior.lastGnssRecordedAt();
                double driftFromAnchor = gnssAnchorTime == null
                        ? stepDist
                        : GeoMath.haversineMeters(prior.rawLatitude(), prior.rawLongitude(), candidate[0], candidate[1]);
                if (driftFromAnchor <= properties.maxDeadReckoningDriftMeters()) {
                    estLat = candidate[0];
                    estLon = candidate[1];
                }
            }

            double decayMultiplier = Math.exp(-properties.deadReckoningDecayRate() * Math.max(1.0, totalDrSeconds));
            double baseline = Math.min(prior.confidenceScore(), 0.78);
            decayedConfidence = Math.max(0.15, baseline * decayMultiplier);
            note = "Short-term bounded dead reckoning (" + Math.round(totalDrSeconds)
                    + "s); confidence decays rapidly and does not guarantee exact indoor positioning.";
        }

        double estAccuracy = Math.min(
                properties.maxAcceptedAccuracyMeters(),
                Math.max(prior.estimatedAccuracyMeters(), 12.0) + totalDrSeconds * 1.8
        );

        return new PartnerLocationState(
                deliveryId,
                partnerId,
                rawLat,
                rawLon,
                accuracy,
                estLat,
                estLon,
                round2(estAccuracy),
                prior.varianceNorthM2() + 8.0 * Math.max(1.0, dt),
                prior.varianceEastM2() + 8.0 * Math.max(1.0, dt),
                0.0,
                0.0,
                speed,
                bearing,
                round3(decayedConfidence),
                LocationSource.DEAD_RECKONING,
                EstimationMode.DEAD_RECKONING,
                poorAccuracy,
                drStart,
                prior.lastGnssRecordedAt(),
                prior.lastSampledAt(),
                prior.lastSampledLat(),
                prior.lastSampledLon(),
                prior.lastSampledMode(),
                input.recordedAt(),
                now,
                note
        );
    }

    private record CorridorSnapMatch(String label, double latitude, double longitude, double distanceMeters) {}

    private CorridorSnapMatch findBestCorridorSnap(
            double lat,
            double lon,
            List<CorridorSegmentDto> segments
    ) {
        if (segments == null || segments.isEmpty()) {
            return null;
        }
        CorridorSnapMatch best = null;
        for (CorridorSegmentDto seg : segments) {
            GeoMath.ProjectionResult proj = GeoMath.projectOntoSegment(
                    lat,
                    lon,
                    seg.start().latitude(),
                    seg.start().longitude(),
                    seg.end().latitude(),
                    seg.end().longitude()
            );
            if (proj.distanceMeters() <= properties.snapRadiusMeters()) {
                if (best == null || proj.distanceMeters() < best.distanceMeters()) {
                    String label = seg.label() != null && !seg.label().isBlank() ? seg.label() : "access-path";
                    best = new CorridorSnapMatch(label, proj.latitude(), proj.longitude(), proj.distanceMeters());
                }
            }
        }
        return best;
    }

    private double computeGnssConfidence(double accuracyMeters, boolean poorAccuracy) {
        double normalized = Math.max(0.20, Math.min(0.95, 1.0 - (accuracyMeters / 120.0)));
        if (poorAccuracy) {
            normalized = Math.min(normalized, 0.55);
        }
        return normalized;
    }

    private Double computeBearing(double velNorth, double velEast, Double fallback) {
        if (Math.hypot(velNorth, velEast) < 0.4) {
            return fallback;
        }
        double deg = Math.toDegrees(Math.atan2(velEast, velNorth));
        return round2((deg + 360.0) % 360.0);
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
