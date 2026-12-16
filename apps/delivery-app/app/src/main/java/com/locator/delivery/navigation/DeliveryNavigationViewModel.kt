package com.locator.delivery.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.locator.delivery.location.CoordinateSample
import com.locator.delivery.location.DeliveryLocationCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DeliveryNavigationUiState(
    val currentScreen: DeliveryNavScreen = DeliveryNavScreen.ASSIGNMENTS,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val assignments: List<DeliveryAssignment> = emptyList(),
    val selectedAssignment: DeliveryAssignment? = null,
    val destinationDetail: DestinationDetail? = null,
    val entrances: List<EntranceOption> = emptyList(),
    val handoverPoints: List<HandoverPointOption> = emptyList(),
    val handoverRecommendation: HandoverRecommendation? = null,
    val selectedEntranceId: String? = null,
    val selectedHandoverPointId: String? = null,
    val selectedProfile: TravelProfile = TravelProfile.TWO_WHEELER,
    val currentLocation: CoordinateSample = CoordinateSample(12.9680, 77.5900, 8.0),
    val activeRoute: NavigationRoute? = null,
    val selectedAlternativeIndex: Int? = null,
    val progress: TurnByTurnProgress = TurnByTurnProgress(),
    val recalculationCount: Int = 0,
    val trackingActive: Boolean = false,
    val deliveryCompleted: Boolean = false
)

class DeliveryNavigationViewModel(
    private val repository: DeliveryNavigationRepository,
    private val navigationEngine: TurnByTurnNavigationEngine = LocatorTurnByTurnEngine(),
    private val locationCoordinator: DeliveryLocationCoordinator? = null,
    private val customScope: CoroutineScope? = null
) : ViewModel() {

    private val scope: CoroutineScope
        get() = customScope ?: viewModelScope

    private val _uiState = MutableStateFlow(DeliveryNavigationUiState())
    val uiState: StateFlow<DeliveryNavigationUiState> = _uiState.asStateFlow()

    fun loadAssignments() {
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching { repository.fetchDeliveries() }
                .onSuccess { deliveries ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        assignments = deliveries,
                        currentScreen = DeliveryNavScreen.ASSIGNMENTS
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to load deliveries"
                    )
                }
        }
    }

    fun selectAssignment(assignment: DeliveryAssignment) {
        scope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                errorMessage = null,
                selectedAssignment = assignment,
                deliveryCompleted = assignment.status == "DELIVERED" || assignment.status == "COMPLETED"
            )
            runCatching {
                val dest = repository.fetchDestination(assignment.destinationId)
                val (entrances, handovers) = if (!dest.buildingId.isNullOrBlank()) {
                    repository.fetchEntrancesAndHandoverPoints(dest.buildingId)
                } else {
                    emptyList<EntranceOption>() to emptyList()
                }
                val recommendation = runCatching {
                    repository.fetchHandoverRecommendations(assignment.id, _uiState.value.currentLocation)
                }.getOrNull()
                listOf(dest, entrances, handovers, recommendation)
            }.onSuccess { resultList ->
                val dest = resultList[0] as DestinationDetail
                @Suppress("UNCHECKED_CAST")
                val entrances = resultList[1] as List<EntranceOption>
                @Suppress("UNCHECKED_CAST")
                val handovers = resultList[2] as List<HandoverPointOption>
                val recommendation = resultList[3] as HandoverRecommendation?

                val defaultEntrance = assignment.selectedEntranceId
                    ?: dest.preferredEntranceId
                    ?: entrances.firstOrNull()?.id
                val defaultHandover = recommendation?.recommendedHandoverPointId
                    ?: assignment.selectedHandoverPointId
                    ?: dest.preferredHandoverPointId
                    ?: handovers.firstOrNull()?.id

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    destinationDetail = dest,
                    entrances = entrances,
                    handoverPoints = handovers,
                    handoverRecommendation = recommendation,
                    selectedEntranceId = defaultEntrance,
                    selectedHandoverPointId = defaultHandover,
                    currentScreen = DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Failed to load destination details"
                )
            }
        }
    }

    fun selectEntrance(entranceId: String) {
        _uiState.value = _uiState.value.copy(selectedEntranceId = entranceId)
    }

    fun selectHandoverPoint(handoverPointId: String) {
        _uiState.value = _uiState.value.copy(selectedHandoverPointId = handoverPointId)
    }

    fun selectProfile(profile: TravelProfile) {
        _uiState.value = _uiState.value.copy(selectedProfile = profile)
    }

    fun selectAlternative(alternativeIndex: Int?) {
        _uiState.value = _uiState.value.copy(selectedAlternativeIndex = alternativeIndex)
    }

    fun updateCurrentLocation(coordinate: CoordinateSample) {
        _uiState.value = _uiState.value.copy(currentLocation = coordinate)
        if (_uiState.value.currentScreen == DeliveryNavScreen.ACTIVE_NAVIGATION) {
            onNavigationLocationTick(coordinate)
        }
    }

    fun loadRoutePreview() {
        val state = _uiState.value
        val assignment = state.selectedAssignment ?: return
        val dest = state.destinationDetail ?: return

        val selectedEntranceCoord = state.entrances.firstOrNull { it.id == state.selectedEntranceId }?.coordinate
        val selectedHandoverCoord = state.handoverPoints.firstOrNull { it.id == state.selectedHandoverPointId }?.coordinate
        val targetCoord = selectedHandoverCoord ?: selectedEntranceCoord ?: dest.coordinate

        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching {
                val selectedHandoverId = state.selectedHandoverPointId
                if (selectedHandoverId != null) {
                    val rec = state.handoverRecommendation
                    val selectedCandidate = rec?.candidates?.firstOrNull { it.handoverPointId == selectedHandoverId }
                    runCatching {
                        repository.selectHandoverPoint(
                            deliveryId = assignment.id,
                            destinationId = dest.id,
                            handoverPointId = selectedHandoverId,
                            overrideCustomerPreference = rec?.customerPreferenceOverridden ?: false,
                            reason = rec?.overrideReason ?: selectedCandidate?.explanation
                        )
                    }
                }
                repository.generateRoute(
                    deliveryId = assignment.id,
                    origin = state.currentLocation,
                    destinationCoordinate = targetCoord,
                    destinationId = dest.id,
                    targetEntranceId = state.selectedEntranceId,
                    targetHandoverPointId = state.selectedHandoverPointId,
                    profile = state.selectedProfile,
                    includeAlternatives = true
                )
            }.onSuccess { route ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    activeRoute = route,
                    selectedAlternativeIndex = null,
                    currentScreen = DeliveryNavScreen.ROUTE_PREVIEW
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Failed to generate route"
                )
            }
        }
    }

    fun startTurnByTurnNavigation() {
        val state = _uiState.value
        val route = state.activeRoute ?: return
        val assignment = state.selectedAssignment ?: return

        navigationEngine.startNavigation(route, state.selectedAlternativeIndex)
        val initialTick = navigationEngine.updateLocation(state.currentLocation)
        val startedTracking = locationCoordinator?.startTracking(assignment.id, scope) ?: false

        _uiState.value = state.copy(
            currentScreen = DeliveryNavScreen.ACTIVE_NAVIGATION,
            progress = initialTick.progress,
            trackingActive = startedTracking,
            errorMessage = null
        )

        scope.launch {
            runCatching { repository.updateDeliveryStatus(assignment.id, "EN_ROUTE") }
                .onSuccess { updated ->
                    _uiState.value = _uiState.value.copy(selectedAssignment = updated)
                }
        }
    }

    fun onNavigationLocationTick(coordinate: CoordinateSample) {
        val state = _uiState.value
        val route = state.activeRoute ?: return
        val tick = navigationEngine.updateLocation(coordinate)
        _uiState.value = state.copy(
            currentLocation = coordinate,
            progress = tick.progress
        )

        if (tick.shouldRecalculate) {
            triggerRouteRecalculation(route, coordinate, "Off-route deviation (${tick.progress.offRouteDistanceMeters}m)")
        }
    }

    fun triggerRouteRecalculation(route: NavigationRoute, currentLocation: CoordinateSample, reason: String) {
        scope.launch {
            runCatching {
                repository.recalculateRoute(
                    routeId = route.id,
                    currentLocation = currentLocation,
                    targetEntranceId = _uiState.value.selectedEntranceId,
                    targetHandoverPointId = _uiState.value.selectedHandoverPointId,
                    reason = reason
                )
            }.onSuccess { updatedRoute ->
                navigationEngine.startNavigation(updatedRoute, null)
                val updatedTick = navigationEngine.updateLocation(currentLocation)
                _uiState.value = _uiState.value.copy(
                    activeRoute = updatedRoute,
                    selectedAlternativeIndex = null,
                    progress = updatedTick.progress,
                    recalculationCount = _uiState.value.recalculationCount + 1,
                    errorMessage = null
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    errorMessage = err.message ?: "Route recalculation failed"
                )
            }
        }
    }

    fun markArrivedAtGate() {
        val assignment = _uiState.value.selectedAssignment ?: return
        scope.launch {
            runCatching { repository.updateDeliveryStatus(assignment.id, "ARRIVED_AT_GATE") }
                .onSuccess { updated ->
                    _uiState.value = _uiState.value.copy(selectedAssignment = updated)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(errorMessage = err.message)
                }
        }
    }

    fun completeActiveDelivery(handoverNote: String? = null) {
        val assignment = _uiState.value.selectedAssignment ?: return
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching { repository.completeDelivery(assignment.id, handoverNote) }
                .onSuccess { completed ->
                    navigationEngine.stopNavigation()
                    locationCoordinator?.stopTracking()
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        selectedAssignment = completed,
                        trackingActive = false,
                        deliveryCompleted = true
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to complete delivery"
                    )
                }
        }
    }

    fun navigateBackTo(screen: DeliveryNavScreen) {
        if (screen != DeliveryNavScreen.ACTIVE_NAVIGATION) {
            navigationEngine.stopNavigation()
            locationCoordinator?.stopTracking()
        }
        _uiState.value = _uiState.value.copy(
            currentScreen = screen,
            trackingActive = false,
            errorMessage = null
        )
    }

    override fun onCleared() {
        super.onCleared()
        navigationEngine.stopNavigation()
        locationCoordinator?.stopTracking()
    }
}
