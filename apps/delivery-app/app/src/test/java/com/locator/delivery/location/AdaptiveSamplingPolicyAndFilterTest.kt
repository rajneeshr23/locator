package com.locator.delivery.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveSamplingPolicyAndFilterTest {

    private val policy = AdaptiveSamplingPolicy()
    private val filter = ObservationFilter(
        poorAccuracyThresholdMeters = 60.0,
        hardDiscardAccuracyMeters = 300.0,
        maxAgeMs = 120_000L,
        maxFutureSkewMs = 15_000L
    )

    @Test
    fun `adapts sampling interval and batching to battery level and movement state`() {
        val walkingHealthy = policy.selectConfig(
            batteryPercent = 85,
            isCharging = false,
            movementState = MovementState.WALKING,
            activeDelivery = true
        )
        val stationaryLowBattery = policy.selectConfig(
            batteryPercent = 22,
            isCharging = false,
            movementState = MovementState.STATIONARY,
            activeDelivery = true
        )
        val criticalBattery = policy.selectConfig(
            batteryPercent = 10,
            isCharging = false,
            movementState = MovementState.DRIVING,
            activeDelivery = true
        )

        assertEquals(LocationPriority.HIGH_ACCURACY, walkingHealthy.priority)
        assertTrue(walkingHealthy.intervalMs < stationaryLowBattery.intervalMs)
        assertEquals(LocationPriority.LOW_POWER, criticalBattery.priority)
        assertTrue(criticalBattery.maxBatchSize > walkingHealthy.maxBatchSize)
    }

    @Test
    fun `filters stale future invalid and rejects extreme inaccuracy while flagging poor GPS`() {
        val now = 1_797_400_000_000L

        assertTrue(
            filter.evaluate(92.0, 77.59, 5.0, 1.0, 90.0, LocationSource.GNSS, now, now)
                is FilterOutcome.Rejected
        )
        assertTrue(
            filter.evaluate(12.97, 77.59, 420.0, 1.0, 90.0, LocationSource.GNSS, now, now)
                is FilterOutcome.Rejected
        )
        assertTrue(
            filter.evaluate(12.97, 77.59, 8.0, 1.0, 90.0, LocationSource.GNSS, now - 150_000L, now)
                is FilterOutcome.Rejected
        )
        assertTrue(
            filter.evaluate(12.97, 77.59, 8.0, 1.0, 90.0, LocationSource.GNSS, now + 30_000L, now)
                is FilterOutcome.Rejected
        )

        val good = filter.evaluate(12.9716, 77.5946, 12.0, 2.0, 45.0, LocationSource.FUSED, now, now)
        assertTrue(good is FilterOutcome.Accepted)
        assertFalse((good as FilterOutcome.Accepted).observation.poorAccuracyFlag)

        val noisy = filter.evaluate(12.9716, 77.5946, 95.0, 1.5, 45.0, LocationSource.FUSED, now, now)
        assertTrue(noisy is FilterOutcome.Accepted)
        assertTrue((noisy as FilterOutcome.Accepted).observation.poorAccuracyFlag)
    }
}
