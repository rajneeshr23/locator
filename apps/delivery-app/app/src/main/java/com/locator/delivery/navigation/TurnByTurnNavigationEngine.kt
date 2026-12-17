package com.locator.delivery.navigation

import com.locator.delivery.location.CoordinateSample
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class NavigationEngineTick(
    val progress: TurnByTurnProgress,
    val shouldRecalculate: Boolean,
    val reachedArrival: Boolean
)

/**
 * Provider-independent turn-by-turn navigation abstraction isolating Mapbox Navigation SDK
 * or backend-driven route tracking from ViewModels, Compose UI, and JVM unit tests.
 */
interface TurnByTurnNavigationEngine {
    val engineName: String
    fun startNavigation(route: NavigationRoute, selectedAlternativeIndex: Int? = null)
    fun updateLocation(current: CoordinateSample): NavigationEngineTick
    fun stopNavigation()
}

/**
 * Decodes Google/Mapbox 1e-5 encoded polylines and evaluates off-route deviation, active maneuver step,
 * ETA/remaining distance, and entrance arrival radius cleanly on JVM and Android.
 */
class LocatorTurnByTurnEngine(
    private val offRouteThresholdMeters: Double = 40.0,
    private val arrivalRadiusMeters: Double = 22.0,
    private val recalcCooldownMs: Long = 10_000L,
    private val maxRecalcAccuracyMeters: Double = 60.0,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : TurnByTurnNavigationEngine {

    override val engineName: String = "locator-provider-independent"

    private var activeRoute: NavigationRoute? = null
    private var activePolyline: List<CoordinateSample> = emptyList()
    private var activeSteps: List<ManeuverStep> = emptyList()
    private var lastRecalcTriggerMs: Long = 0L

    override fun startNavigation(route: NavigationRoute, selectedAlternativeIndex: Int?) {
        activeRoute = route
        val alternative = selectedAlternativeIndex?.let { idx ->
            route.alternatives.firstOrNull { it.alternativeIndex == idx }
        }
        val polylineStr = alternative?.encodedPolyline ?: route.encodedPolyline
        val decoded = decodePolyline(polylineStr)
        activePolyline = if (decoded.size >= 2) decoded else listOf(route.origin, route.destination)
        activeSteps = if (alternative != null && alternative.steps.isNotEmpty()) alternative.steps else route.steps
        lastRecalcTriggerMs = 0L
    }

    override fun updateLocation(current: CoordinateSample): NavigationEngineTick {
        val route = activeRoute ?: return NavigationEngineTick(
            progress = TurnByTurnProgress(),
            shouldRecalculate = false,
            reachedArrival = false
        )

        val distanceToTarget = haversineMeters(
            current.latitude,
            current.longitude,
            route.destination.latitude,
            route.destination.longitude
        )
        val arrived = distanceToTarget <= arrivalRadiusMeters

        val offRouteDistance = minDistanceToPolylineMeters(current, activePolyline)
        val hasReliableFix = current.accuracyMeters <= maxRecalcAccuracyMeters
        val offRoute = !arrived && offRouteDistance > offRouteThresholdMeters
        val now = clockMs()
        val triggerRecalc = if (hasReliableFix && offRoute && (lastRecalcTriggerMs == 0L || now - lastRecalcTriggerMs >= recalcCooldownMs)) {
            lastRecalcTriggerMs = now
            true
        } else {
            false
        }

        val stepIndex = resolveClosestStepIndex(current, activeSteps, arrived)
        val activeStep = activeSteps.getOrNull(stepIndex)

        val speedRef = when (route.profile) {
            TravelProfile.DRIVING -> 11.0
            TravelProfile.TWO_WHEELER -> 9.0
            TravelProfile.WALKING -> 1.4
        }
        val remainingMeters = if (arrived) 0.0 else distanceToTarget
        val remainingDuration = if (arrived) 0L else max(1L, kotlin.math.round(remainingMeters / speedRef).toLong())

        return NavigationEngineTick(
            progress = TurnByTurnProgress(
                activeStepIndex = stepIndex,
                activeStep = activeStep,
                remainingDistanceMeters = Math.round(remainingMeters * 10.0) / 10.0,
                remainingDurationSeconds = remainingDuration,
                offRouteDistanceMeters = Math.round(offRouteDistance * 10.0) / 10.0,
                offRouteDetected = offRoute,
                arrivedAtTarget = arrived
            ),
            shouldRecalculate = triggerRecalc,
            reachedArrival = arrived
        )
    }

    override fun stopNavigation() {
        activeRoute = null
        activePolyline = emptyList()
        activeSteps = emptyList()
        lastRecalcTriggerMs = 0L
    }

    private fun resolveClosestStepIndex(
        current: CoordinateSample,
        steps: List<ManeuverStep>,
        arrived: Boolean
    ): Int {
        if (steps.isEmpty()) return 0
        if (arrived) return steps.lastIndex
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for ((index, step) in steps.withIndex()) {
            val loc = step.location ?: continue
            val d = haversineMeters(current.latitude, current.longitude, loc.latitude, loc.longitude)
            if (d < bestDist) {
                bestDist = d
                bestIdx = index
            }
        }
        return bestIdx
    }

    companion object {
        private const val EARTH_RADIUS_M = 6_371_000.0

        fun decodePolyline(encoded: String): List<CoordinateSample> {
            if (encoded.isBlank()) return emptyList()
            val poly = mutableListOf<CoordinateSample>()
            var index = 0
            var lat = 0
            var lon = 0
            while (index < encoded.length) {
                var result = 0
                var shift = 0
                var b: Int
                do {
                    if (index >= encoded.length) return poly
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20)
                val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
                lat += dLat

                result = 0
                shift = 0
                do {
                    if (index >= encoded.length) return poly
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20)
                val dLon = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
                lon += dLon

                poly.add(CoordinateSample(lat / 1e5, lon / 1e5, 5.0))
            }
            return poly
        }

        fun minDistanceToPolylineMeters(point: CoordinateSample, polyline: List<CoordinateSample>): Double {
            if (polyline.isEmpty()) return 0.0
            if (polyline.size == 1) {
                return haversineMeters(point.latitude, point.longitude, polyline[0].latitude, polyline[0].longitude)
            }
            var minDist = Double.MAX_VALUE
            for (i in 0 until polyline.lastIndex) {
                val d = pointToSegmentDistanceMeters(point, polyline[i], polyline[i + 1])
                if (d < minDist) {
                    minDist = d
                }
            }
            return minDist
        }

        private fun pointToSegmentDistanceMeters(
            p: CoordinateSample,
            a: CoordinateSample,
            b: CoordinateSample
        ): Double {
            val latScale = 111_320.0
            val lonScale = max(1_000.0, 111_320.0 * cos(Math.toRadians(a.latitude)))
            val px = (p.longitude - a.longitude) * lonScale
            val py = (p.latitude - a.latitude) * latScale
            val bx = (b.longitude - a.longitude) * lonScale
            val by = (b.latitude - a.latitude) * latScale
            val lenSq = bx * bx + by * by
            val t = if (lenSq < 1e-6) 0.0 else max(0.0, min(1.0, (px * bx + py * by) / lenSq))
            return hypot(px - t * bx, py - t * by)
        }

        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2.0) * sin(dLon / 2.0)
            return EARTH_RADIUS_M * 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
        }
    }
}
