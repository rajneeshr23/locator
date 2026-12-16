package com.locator.delivery.navigation

import com.locator.delivery.location.CoordinateSample

enum class TravelProfile {
    DRIVING,
    TWO_WHEELER,
    WALKING
}

enum class DeliveryNavScreen {
    ASSIGNMENTS,
    ENTRANCE_HANDOVER_SELECT,
    ROUTE_PREVIEW,
    ACTIVE_NAVIGATION,
    DELIVERY_CHAT
}

data class DeliveryAssignment(
    val id: String,
    val destinationId: String,
    val customerId: String,
    val deliveryPartnerId: String?,
    val status: String,
    val selectedEntranceId: String? = null,
    val selectedHandoverPointId: String? = null,
    val updatedAt: String = ""
)

data class DestinationDetail(
    val id: String,
    val name: String,
    val address: String,
    val buildingId: String? = null,
    val buildingName: String? = null,
    val tower: String? = null,
    val floor: String? = null,
    val flatNumber: String? = null,
    val landmarkNotes: String? = null,
    val coordinate: CoordinateSample,
    val preferredEntranceId: String? = null,
    val preferredHandoverPointId: String? = null,
    val verificationStatus: String = "UNVERIFIED"
)

data class EntranceOption(
    val id: String,
    val buildingId: String,
    val name: String,
    val entranceType: String,
    val coordinate: CoordinateSample,
    val verificationStatus: String,
    val restricted: Boolean = false
)

data class HandoverPointOption(
    val id: String,
    val buildingId: String,
    val name: String,
    val pointType: String,
    val coordinate: CoordinateSample,
    val verificationStatus: String,
    val accessible: Boolean = true,
    val navigationInstructions: String? = null
)

data class RankedHandoverCandidate(
    val handoverPointId: String,
    val name: String,
    val pointType: String,
    val coordinate: CoordinateSample? = null,
    val rank: Int,
    val score: Double,
    val verificationStatus: String,
    val accessible: Boolean? = null,
    val customerPreferred: Boolean = false,
    val distanceMeters: Double? = null,
    val restrictions: List<String> = emptyList(),
    val navigationInstructions: String? = null,
    val explanation: String
)

data class ExcludedHandoverCandidate(
    val handoverPointId: String,
    val name: String,
    val pointType: String,
    val verificationStatus: String,
    val customerPreferred: Boolean,
    val restrictions: List<String>,
    val exclusionReason: String
)

data class HandoverRecommendation(
    val recommendationId: String,
    val deliveryId: String?,
    val destinationId: String?,
    val recommendedHandoverPointId: String,
    val customerPreferenceOverridden: Boolean,
    val overrideReason: String? = null,
    val candidates: List<RankedHandoverCandidate>,
    val excludedCandidates: List<ExcludedHandoverCandidate> = emptyList()
)

data class ManeuverStep(
    val instruction: String,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val maneuverType: String,
    val maneuverModifier: String? = null,
    val streetName: String = "",
    val location: CoordinateSample? = null
)

data class RouteAlternative(
    val alternativeIndex: Int,
    val summary: String,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val encodedPolyline: String,
    val steps: List<ManeuverStep>
)

data class LastFiftyMetersGuidance(
    val buildingName: String? = null,
    val tower: String? = null,
    val floor: String? = null,
    val flatNumber: String? = null,
    val entranceName: String? = null,
    val entranceVerificationStatus: String? = null,
    val handoverPointName: String? = null,
    val handoverInstructions: String? = null,
    val accessPathInstructions: List<String> = emptyList(),
    val landmarkNotes: String? = null
)

data class NavigationRoute(
    val id: String,
    val deliveryId: String,
    val destinationId: String?,
    val targetEntranceId: String?,
    val targetHandoverPointId: String?,
    val provider: String,
    val profile: TravelProfile,
    val origin: CoordinateSample,
    val destination: CoordinateSample,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val encodedPolyline: String,
    val instructions: List<String>,
    val steps: List<ManeuverStep>,
    val alternatives: List<RouteAlternative>,
    val lastFiftyMetersGuidance: LastFiftyMetersGuidance? = null,
    val recalculatedFromRouteId: String? = null,
    val recalculationReason: String? = null
)

data class TurnByTurnProgress(
    val activeStepIndex: Int = 0,
    val activeStep: ManeuverStep? = null,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Long = 0L,
    val offRouteDistanceMeters: Double = 0.0,
    val offRouteDetected: Boolean = false,
    val arrivedAtTarget: Boolean = false
)
