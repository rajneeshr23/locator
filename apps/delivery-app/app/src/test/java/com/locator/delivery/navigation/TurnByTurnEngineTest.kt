package com.locator.delivery.navigation

import com.locator.delivery.location.CoordinateSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnByTurnEngineTest {

    @Test
    fun `decodes polyline detects off-route deviation triggers recalculation and detects arrival`() {
        var nowMs = 1_797_400_000_000L
        val engine = LocatorTurnByTurnEngine(
            offRouteThresholdMeters = 40.0,
            arrivalRadiusMeters = 25.0,
            recalcCooldownMs = 10_000L,
            clockMs = { nowMs }
        )

        // Straight segment from (12.9700, 77.5900) to (12.9700, 77.5940) (~434m east)
        val route = NavigationRoute(
            id = "route-1",
            deliveryId = "del-1",
            destinationId = "dest-1",
            targetEntranceId = "ent-1",
            targetHandoverPointId = "hp-1",
            provider = "mock",
            profile = TravelProfile.TWO_WHEELER,
            origin = CoordinateSample(12.9700, 77.5900, 5.0),
            destination = CoordinateSample(12.9700, 77.5940, 5.0),
            distanceMeters = 434.0,
            durationSeconds = 48L,
            encodedPolyline = "",
            instructions = listOf("Head east", "Arrive at Gate 2"),
            steps = listOf(
                ManeuverStep("Head east", 400.0, 44L, "depart", "straight", "Main Rd", CoordinateSample(12.9700, 77.5900, 5.0)),
                ManeuverStep("Arrive at Gate 2", 34.0, 4L, "arrive", "straight", "Gate Lane", CoordinateSample(12.9700, 77.5940, 5.0))
            ),
            alternatives = emptyList()
        )

        engine.startNavigation(route)

        // On-route point ~200m along path
        val onRoute = engine.updateLocation(CoordinateSample(12.97002, 77.5920, 5.0))
        assertFalse(onRoute.progress.offRouteDetected)
        assertFalse(onRoute.shouldRecalculate)
        assertFalse(onRoute.reachedArrival)

        // Off-route ~110m north -> triggers recalculation
        val offRoute = engine.updateLocation(CoordinateSample(12.9710, 77.5920, 6.0))
        assertTrue(offRoute.progress.offRouteDetected)
        assertTrue(offRoute.shouldRecalculate)
        assertTrue(offRoute.progress.offRouteDistanceMeters > 40.0)

        // Within cooldown window (<10s) -> does not spam recalculation
        nowMs += 3_000L
        val cooldown = engine.updateLocation(CoordinateSample(12.9711, 77.5921, 6.0))
        assertTrue(cooldown.progress.offRouteDetected)
        assertFalse(cooldown.shouldRecalculate)

        // Near target entrance (~10m away) -> triggers arrival detection
        val arrived = engine.updateLocation(CoordinateSample(12.97005, 77.59395, 5.0))
        assertTrue(arrived.reachedArrival)
        assertTrue(arrived.progress.arrivedAtTarget)
        assertEquals(0.0, arrived.progress.remainingDistanceMeters, 0.01)
    }

    @Test
    fun `degraded GPS accuracy suppresses aggressive off-route recalculation until accurate fix returns`() {
        var nowMs = 1_797_400_100_000L
        val engine = LocatorTurnByTurnEngine(
            offRouteThresholdMeters = 40.0,
            arrivalRadiusMeters = 25.0,
            recalcCooldownMs = 10_000L,
            maxRecalcAccuracyMeters = 60.0,
            clockMs = { nowMs }
        )

        val route = NavigationRoute(
            id = "route-gps-guard",
            deliveryId = "del-2",
            destinationId = "dest-2",
            targetEntranceId = "ent-2",
            targetHandoverPointId = "hp-2",
            provider = "mock",
            profile = TravelProfile.TWO_WHEELER,
            origin = CoordinateSample(12.9700, 77.5900, 5.0),
            destination = CoordinateSample(12.9700, 77.5940, 5.0),
            distanceMeters = 434.0,
            durationSeconds = 48L,
            encodedPolyline = "",
            instructions = listOf("Head east", "Arrive at Gate 2"),
            steps = emptyList(),
            alternatives = emptyList()
        )
        engine.startNavigation(route)

        // Poor GPS spike (~110m off-route with 125m uncertainty) must NOT trigger recalculation
        val noisyTick = engine.updateLocation(CoordinateSample(12.9710, 77.5920, accuracyMeters = 125.0))
        assertTrue(noisyTick.progress.offRouteDetected)
        assertFalse(noisyTick.shouldRecalculate)

        // Once reliable GPS fix returns off-route (8m accuracy), recalculation is allowed
        val accurateOffRoute = engine.updateLocation(CoordinateSample(12.9710, 77.5920, accuracyMeters = 8.0))
        assertTrue(accurateOffRoute.progress.offRouteDetected)
        assertTrue(accurateOffRoute.shouldRecalculate)
    }
}
