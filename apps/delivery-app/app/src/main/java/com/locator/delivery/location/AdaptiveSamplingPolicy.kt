package com.locator.delivery.location

/**
 * Adapts location sampling cadence and upload batching to battery level, charging state,
 * and movement velocity so active deliveries stay responsive without battery or radio drain.
 */
class AdaptiveSamplingPolicy(
    private val criticalBatteryPercent: Int = 15,
    private val lowBatteryPercent: Int = 30
) {
    fun resolveMovementState(speedMps: Double?): MovementState {
        if (speedMps == null || speedMps < 0.4) {
            return MovementState.STATIONARY
        }
        return if (speedMps >= 4.5) MovementState.DRIVING else MovementState.WALKING
    }

    fun selectConfig(
        batteryPercent: Int,
        isCharging: Boolean,
        movementState: MovementState,
        activeDelivery: Boolean
    ): SamplingConfig {
        if (!activeDelivery) {
            return SamplingConfig(
                intervalMs = 30_000L,
                minUpdateDistanceMeters = 50f,
                priority = LocationPriority.LOW_POWER,
                maxBatchSize = 20,
                maxBatchAgeMs = 60_000L
            )
        }

        if (!isCharging && batteryPercent <= criticalBatteryPercent) {
            return SamplingConfig(
                intervalMs = 20_000L,
                minUpdateDistanceMeters = 35f,
                priority = LocationPriority.LOW_POWER,
                maxBatchSize = 15,
                maxBatchAgeMs = 45_000L
            )
        }

        if (!isCharging && batteryPercent <= lowBatteryPercent) {
            return when (movementState) {
                MovementState.STATIONARY -> SamplingConfig(
                    intervalMs = 18_000L,
                    minUpdateDistanceMeters = 25f,
                    priority = LocationPriority.BALANCED_POWER,
                    maxBatchSize = 12,
                    maxBatchAgeMs = 30_000L
                )
                MovementState.WALKING -> SamplingConfig(
                    intervalMs = 8_000L,
                    minUpdateDistanceMeters = 10f,
                    priority = LocationPriority.BALANCED_POWER,
                    maxBatchSize = 8,
                    maxBatchAgeMs = 15_000L
                )
                MovementState.DRIVING -> SamplingConfig(
                    intervalMs = 6_000L,
                    minUpdateDistanceMeters = 15f,
                    priority = LocationPriority.BALANCED_POWER,
                    maxBatchSize = 8,
                    maxBatchAgeMs = 12_000L
                )
            }
        }

        return when (movementState) {
            MovementState.STATIONARY -> SamplingConfig(
                intervalMs = 12_000L,
                minUpdateDistanceMeters = 15f,
                priority = LocationPriority.BALANCED_POWER,
                maxBatchSize = 10,
                maxBatchAgeMs = 25_000L
            )
            MovementState.WALKING -> SamplingConfig(
                intervalMs = 3_000L,
                minUpdateDistanceMeters = 3f,
                priority = LocationPriority.HIGH_ACCURACY,
                maxBatchSize = 5,
                maxBatchAgeMs = 8_000L
            )
            MovementState.DRIVING -> SamplingConfig(
                intervalMs = 2_000L,
                minUpdateDistanceMeters = 8f,
                priority = LocationPriority.HIGH_ACCURACY,
                maxBatchSize = 6,
                maxBatchAgeMs = 6_000L
            )
        }
    }
}
