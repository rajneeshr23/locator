package com.locator.delivery.location

sealed interface FilterOutcome {
    data class Accepted(val observation: CollectedObservation) : FilterOutcome
    data class Rejected(val reason: String) : FilterOutcome
}

/**
 * Filters out invalid, stale, future-skewed, or unusable GPS readings while flagging
 * degraded-accuracy fixes so downstream estimation can apply reduced weight or dead reckoning.
 */
class ObservationFilter(
    private val poorAccuracyThresholdMeters: Double = 60.0,
    private val hardDiscardAccuracyMeters: Double = 300.0,
    private val maxAgeMs: Long = 120_000L,
    private val maxFutureSkewMs: Long = 15_000L
) {
    fun evaluate(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        speedMps: Double?,
        bearingDegrees: Double?,
        source: LocationSource,
        recordedAtEpochMs: Long,
        nowEpochMs: Long,
        stepCountDelta: Int? = null
    ): FilterOutcome {
        if (!latitude.isFinite() || latitude < -90.0 || latitude > 90.0) {
            return FilterOutcome.Rejected("Invalid WGS-84 latitude: $latitude")
        }
        if (!longitude.isFinite() || longitude < -180.0 || longitude > 180.0) {
            return FilterOutcome.Rejected("Invalid WGS-84 longitude: $longitude")
        }
        if (!accuracyMeters.isFinite() || accuracyMeters < 0.0) {
            return FilterOutcome.Rejected("Negative or non-finite accuracy: $accuracyMeters")
        }
        if (accuracyMeters > hardDiscardAccuracyMeters) {
            return FilterOutcome.Rejected("Accuracy ${accuracyMeters}m exceeds hard ceiling ${hardDiscardAccuracyMeters}m")
        }
        if (recordedAtEpochMs < nowEpochMs - maxAgeMs) {
            return FilterOutcome.Rejected("Stale observation older than ${maxAgeMs}ms")
        }
        if (recordedAtEpochMs > nowEpochMs + maxFutureSkewMs) {
            return FilterOutcome.Rejected("Future-skewed timestamp exceeds ${maxFutureSkewMs}ms")
        }

        val normalizedSpeed = speedMps?.takeIf { it.isFinite() && it >= 0.0 }
        val normalizedBearing = bearingDegrees?.takeIf { it.isFinite() && it in 0.0..360.0 }
        val poorFlag = accuracyMeters > poorAccuracyThresholdMeters

        return FilterOutcome.Accepted(
            CollectedObservation(
                coordinate = CoordinateSample(latitude, longitude, accuracyMeters),
                speedMps = normalizedSpeed,
                bearingDegrees = normalizedBearing,
                source = source,
                stepCountDelta = stepCountDelta,
                recordedAtEpochMs = recordedAtEpochMs,
                poorAccuracyFlag = poorFlag
            )
        )
    }
}
