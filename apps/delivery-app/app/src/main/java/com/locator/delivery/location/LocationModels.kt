package com.locator.delivery.location

enum class LocationSource {
    GNSS,
    FUSED,
    DEAD_RECKONING,
    MAP_MATCHED
}

enum class MovementState {
    STATIONARY,
    WALKING,
    DRIVING
}

enum class LocationPriority {
    HIGH_ACCURACY,
    BALANCED_POWER,
    LOW_POWER
}

data class CoordinateSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double
)

data class CollectedObservation(
    val coordinate: CoordinateSample,
    val speedMps: Double?,
    val bearingDegrees: Double?,
    val source: LocationSource,
    val stepCountDelta: Int? = null,
    val recordedAtEpochMs: Long,
    val poorAccuracyFlag: Boolean = false
)

data class DeadReckoningCue(
    val stepCountDelta: Int,
    val headingDegrees: Double?,
    val estimatedSpeedMps: Double,
    val recordedAtEpochMs: Long
)

data class SamplingConfig(
    val intervalMs: Long,
    val minUpdateDistanceMeters: Float,
    val priority: LocationPriority,
    val maxBatchSize: Int,
    val maxBatchAgeMs: Long
)
