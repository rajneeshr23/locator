package com.locator.delivery.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.locator.delivery.communication.ChatMessageItem
import com.locator.delivery.communication.CommunicationRepository
import com.locator.delivery.communication.ConversationSummary
import com.locator.delivery.communication.DeliveryTemplateOption
import com.locator.delivery.communication.WebSocketConnectionStatus
import com.locator.delivery.location.CoordinateSample
import com.locator.delivery.location.DeliveryLocationCoordinator
import com.locator.delivery.offline.CacheFreshnessStatus
import com.locator.delivery.offline.CachedPhotoContent
import com.locator.delivery.offline.ConnectivityObserver
import com.locator.delivery.offline.LoadedOfflineBundle
import com.locator.delivery.offline.NetworkConnectivityLevel
import com.locator.delivery.offline.OfflineBundleManager
import com.locator.delivery.offline.OfflineMapPackageManager
import com.locator.delivery.offline.OfflineSyncEngine
import com.locator.delivery.offline.OfflineTileProgress
import com.locator.delivery.offline.OutboxSyncStatus
import com.locator.delivery.offline.StorageUsageBreakdown
import com.locator.delivery.offline.SyncConnectivityState
import com.locator.delivery.offline.SyncOutboxEntity
import com.locator.delivery.offline.deriveSyncConnectivityState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.Closeable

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
    val deliveryCompleted: Boolean = false,
    val networkConnectivityLevel: NetworkConnectivityLevel = NetworkConnectivityLevel.ONLINE,
    val syncConnectivityState: SyncConnectivityState = SyncConnectivityState.ONLINE,
    val cachedBundle: LoadedOfflineBundle? = null,
    val offlineFreshnessStatus: CacheFreshnessStatus? = null,
    val offlineCapabilityWarning: String? = null,
    val offlineTileProgress: OfflineTileProgress? = null,
    val storageUsage: StorageUsageBreakdown? = null,
    val openedPhoto: CachedPhotoContent? = null,
    val outboxItems: List<SyncOutboxEntity> = emptyList(),
    val conflictItems: List<SyncOutboxEntity> = emptyList(),
    val lastFeedbackQueuedMessage: String? = null,
    val chatConversation: ConversationSummary? = null,
    val chatMessages: List<ChatMessageItem> = emptyList(),
    val chatTemplates: List<DeliveryTemplateOption> = emptyList(),
    val chatWsStatus: WebSocketConnectionStatus = WebSocketConnectionStatus.DISCONNECTED,
    val chatReturnScreen: DeliveryNavScreen = DeliveryNavScreen.ACTIVE_NAVIGATION,
    val showMicPrivacyDisclosure: Boolean = false,
    val recordAudioGranted: Boolean = false,
    val chatDraftText: String = "",
    val chatSelectedTemplateKey: String? = null,
    val chatVoiceFallbackMessage: String? = null
)

class DeliveryNavigationViewModel(
    private val repository: DeliveryNavigationRepository,
    private val navigationEngine: TurnByTurnNavigationEngine = LocatorTurnByTurnEngine(),
    private val locationCoordinator: DeliveryLocationCoordinator? = null,
    private val customScope: CoroutineScope? = null,
    private val offlineBundleManager: OfflineBundleManager? = null,
    private val offlineMapManager: OfflineMapPackageManager? = null,
    private val connectivityObserver: ConnectivityObserver? = null,
    private val offlineSyncEngine: OfflineSyncEngine? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val communicationRepository: CommunicationRepository? = null,
    private val preferredPartnerLanguage: String = "hi"
) : ViewModel() {

    private var chatWsConnection: Closeable? = null

    private val scope: CoroutineScope
        get() = customScope ?: viewModelScope

    private val _uiState = MutableStateFlow(DeliveryNavigationUiState())
    val uiState: StateFlow<DeliveryNavigationUiState> = _uiState.asStateFlow()

    init {
        connectivityObserver?.let { observer ->
            scope.launch {
                observer.connectivity.collectLatest { level ->
                    val prev = _uiState.value.networkConnectivityLevel
                    _uiState.value = _uiState.value.copy(networkConnectivityLevel = level)
                    recomputeSyncState()
                    if (level == NetworkConnectivityLevel.ONLINE && prev != NetworkConnectivityLevel.ONLINE) {
                        val hasPending = _uiState.value.outboxItems.any {
                            it.status == OutboxSyncStatus.PENDING.name || it.status == OutboxSyncStatus.FAILED.name
                        }
                        if (hasPending) {
                            syncOfflineOutboxNow()
                        }
                    }
                }
            }
        }
        offlineBundleManager?.let { bundleMgr ->
            scope.launch {
                bundleMgr.observeOutbox().collectLatest { items ->
                    val conflicts = items.filter { it.status == OutboxSyncStatus.CONFLICT_NEEDS_REVIEW.name }
                    _uiState.value = _uiState.value.copy(
                        outboxItems = items,
                        conflictItems = conflicts
                    )
                    recomputeSyncState()
                }
            }
        }
        offlineMapManager?.let { mapMgr ->
            scope.launch {
                mapMgr.activeProgress.collectLatest { progress ->
                    _uiState.value = _uiState.value.copy(offlineTileProgress = progress)
                }
            }
        }
    }

    private fun recomputeSyncState() {
        val state = _uiState.value
        val pendingCount = state.outboxItems.count {
            it.status == OutboxSyncStatus.PENDING.name ||
                it.status == OutboxSyncStatus.SYNCING.name ||
                it.status == OutboxSyncStatus.FAILED.name
        }
        val conflictCount = state.conflictItems.size
        val syncedCount = state.outboxItems.count { it.status == OutboxSyncStatus.SYNCED.name }
        val derived = deriveSyncConnectivityState(
            networkLevel = state.networkConnectivityLevel,
            pendingCount = pendingCount,
            conflictCount = conflictCount,
            syncedCount = syncedCount
        )
        _uiState.value = _uiState.value.copy(syncConnectivityState = derived)
    }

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
            val existingCached = offlineBundleManager?.let { runCatching { it.loadCachedBundle(assignment.id) }.getOrNull() }
            if (_uiState.value.networkConnectivityLevel == NetworkConnectivityLevel.OFFLINE && existingCached != null) {
                val cap = offlineMapManager?.assessOfflineNavigationCapability(existingCached.entity, false, clockMs())
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    destinationDetail = existingCached.destination,
                    activeRoute = existingCached.route,
                    selectedEntranceId = existingCached.entity.entranceId,
                    selectedHandoverPointId = existingCached.entity.handoverPointId,
                    cachedBundle = existingCached,
                    offlineFreshnessStatus = existingCached.freshnessStatus,
                    offlineCapabilityWarning = cap?.warningMessage,
                    currentScreen = DeliveryNavScreen.ROUTE_PREVIEW
                )
                refreshStorageUsageInternal()
                return@launch
            }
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
                    cachedBundle = existingCached,
                    offlineFreshnessStatus = existingCached?.freshnessStatus,
                    currentScreen = DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT
                )
                refreshStorageUsageInternal()
            }.onFailure { err ->
                if (existingCached != null) {
                    val cap = offlineMapManager?.assessOfflineNavigationCapability(existingCached.entity, false, clockMs())
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        destinationDetail = existingCached.destination,
                        activeRoute = existingCached.route,
                        selectedEntranceId = existingCached.entity.entranceId,
                        selectedHandoverPointId = existingCached.entity.handoverPointId,
                        cachedBundle = existingCached,
                        offlineFreshnessStatus = existingCached.freshnessStatus,
                        offlineCapabilityWarning = cap?.warningMessage,
                        currentScreen = DeliveryNavScreen.ROUTE_PREVIEW,
                        errorMessage = null
                    )
                    refreshStorageUsageInternal()
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to load destination details"
                    )
                }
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
        val route = state.activeRoute ?: state.cachedBundle?.route ?: return
        val assignment = state.selectedAssignment ?: return

        navigationEngine.startNavigation(route, state.selectedAlternativeIndex)
        val initialTick = navigationEngine.updateLocation(state.currentLocation)
        val startedTracking = locationCoordinator?.startTracking(assignment.id, scope) ?: false
        val cap = state.cachedBundle?.let {
            offlineMapManager?.assessOfflineNavigationCapability(it.entity, initialTick.progress.offRouteDetected, clockMs())
        }

        _uiState.value = state.copy(
            activeRoute = route,
            currentScreen = DeliveryNavScreen.ACTIVE_NAVIGATION,
            progress = initialTick.progress,
            trackingActive = startedTracking,
            offlineCapabilityWarning = if (state.networkConnectivityLevel == NetworkConnectivityLevel.OFFLINE) {
                cap?.warningMessage ?: "Offline mode: using cached route and guidance."
            } else {
                cap?.warningMessage
            },
            errorMessage = null
        )

        if (state.networkConnectivityLevel != NetworkConnectivityLevel.OFFLINE) {
            scope.launch {
                runCatching { repository.updateDeliveryStatus(assignment.id, "EN_ROUTE") }
                    .onSuccess { updated ->
                        _uiState.value = _uiState.value.copy(selectedAssignment = updated)
                    }
            }
        }
    }

    fun onNavigationLocationTick(coordinate: CoordinateSample) {
        val state = _uiState.value
        val route = state.activeRoute ?: return
        val tick = navigationEngine.updateLocation(coordinate)
        val capability = state.cachedBundle?.let {
            offlineMapManager?.assessOfflineNavigationCapability(it.entity, tick.progress.offRouteDetected, clockMs())
        }
        val warning = if (state.networkConnectivityLevel == NetworkConnectivityLevel.OFFLINE) {
            capability?.warningMessage
        } else {
            state.offlineCapabilityWarning
        }
        _uiState.value = state.copy(
            currentLocation = coordinate,
            progress = tick.progress,
            offlineCapabilityWarning = warning
        )

        if (tick.shouldRecalculate) {
            if (state.networkConnectivityLevel == NetworkConnectivityLevel.OFFLINE && capability?.canRecalculateOffRoute != true) {
                _uiState.value = _uiState.value.copy(
                    offlineCapabilityWarning = capability?.warningMessage
                        ?: "Off-route while offline: cached map tiles do not include offline navigation routing tiles."
                )
            } else {
                triggerRouteRecalculation(route, coordinate, "Off-route deviation (${tick.progress.offRouteDistanceMeters}m)")
            }
        }
    }

    fun triggerRouteRecalculation(route: NavigationRoute, currentLocation: CoordinateSample, reason: String) {
        val state = _uiState.value
        if (state.networkConnectivityLevel == NetworkConnectivityLevel.OFFLINE) {
            val capability = offlineMapManager?.assessOfflineNavigationCapability(state.cachedBundle?.entity, true, clockMs())
            if (capability?.canRecalculateOffRoute != true) {
                _uiState.value = state.copy(
                    offlineCapabilityWarning = capability?.warningMessage
                        ?: "Offline route recalculation unavailable without downloaded navigation routing tiles."
                )
                return
            }
        }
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
            runCatching { repository.updateDeliveryStatus(assignment.id, "ARRIVED_AT_ENTRANCE") }
                .onSuccess { updated ->
                    _uiState.value = _uiState.value.copy(selectedAssignment = updated)
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(errorMessage = err.message)
                }
        }
    }

    fun completeActiveDelivery(handoverNote: String? = null) {
        val state = _uiState.value
        val assignment = state.selectedAssignment ?: return
        val bundleMgr = offlineBundleManager
        if (state.networkConnectivityLevel == NetworkConnectivityLevel.OFFLINE && bundleMgr != null) {
            scope.launch {
                val entry = bundleMgr.queueHandoverCompleted(
                    deliveryId = assignment.id,
                    handoverPointId = state.selectedHandoverPointId,
                    notes = handoverNote
                )
                navigationEngine.stopNavigation()
                locationCoordinator?.stopTracking()
                _uiState.value = _uiState.value.copy(
                    trackingActive = false,
                    deliveryCompleted = true,
                    lastFeedbackQueuedMessage = "Completion queued offline (${entry.idempotencyKey.take(8)})"
                )
            }
            return
        }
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

    fun downloadOfflineBundle(preferredLanguage: String = "hi", includeNavigationTiles: Boolean = false) {
        val state = _uiState.value
        val bundleMgr = offlineBundleManager ?: return
        val assignment = state.selectedAssignment ?: return
        val destination = state.destinationDetail ?: return
        val route = state.activeRoute ?: return
        val entrance = state.entrances.firstOrNull { it.id == state.selectedEntranceId }
        val handover = state.handoverPoints.firstOrNull { it.id == state.selectedHandoverPointId }

        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching {
                bundleMgr.downloadDeliveryBundle(
                    deliveryId = assignment.id,
                    destination = destination,
                    selectedEntrance = entrance,
                    selectedHandover = handover,
                    route = route,
                    preferredLanguage = preferredLanguage,
                    includeNavigationTiles = includeNavigationTiles
                )
            }.onSuccess { loaded ->
                val cap = offlineMapManager?.assessOfflineNavigationCapability(loaded.entity, false, clockMs())
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    cachedBundle = loaded,
                    offlineFreshnessStatus = loaded.freshnessStatus,
                    offlineCapabilityWarning = cap?.warningMessage
                )
                refreshStorageUsageInternal()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Failed to download offline bundle"
                )
            }
        }
    }

    fun cancelOfflineDownload() {
        val deliveryId = _uiState.value.selectedAssignment?.id ?: return
        offlineMapManager?.cancelDownload("delivery-$deliveryId")
    }

    fun retryOfflineDownload(preferredLanguage: String = "hi", includeNavigationTiles: Boolean = false) {
        downloadOfflineBundle(preferredLanguage, includeNavigationTiles)
    }

    fun evictOfflineBundle(evictAll: Boolean = false) {
        val bundleMgr = offlineBundleManager ?: return
        val deliveryId = _uiState.value.selectedAssignment?.id
        scope.launch {
            if (evictAll) {
                bundleMgr.evictAllCache()
            } else if (deliveryId != null) {
                bundleMgr.evictDeliveryCache(deliveryId)
            }
            _uiState.value = _uiState.value.copy(
                cachedBundle = null,
                offlineFreshnessStatus = null,
                openedPhoto = null
            )
            refreshStorageUsageInternal()
        }
    }

    fun refreshStorageUsage() {
        scope.launch { refreshStorageUsageInternal() }
    }

    private suspend fun refreshStorageUsageInternal() {
        val usage = offlineBundleManager?.let { runCatching { it.getStorageUsageBreakdown() }.getOrNull() }
        if (usage != null) {
            _uiState.value = _uiState.value.copy(storageUsage = usage)
        }
    }

    fun openCachedPhoto(mediaId: String) {
        val bundleMgr = offlineBundleManager ?: return
        scope.launch {
            val content = runCatching { bundleMgr.openCachedPhoto(mediaId) }.getOrNull()
            if (content == null) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "Cached photo $mediaId missing or failed SHA-256 verification"
                )
            } else {
                _uiState.value = _uiState.value.copy(openedPhoto = content, errorMessage = null)
            }
        }
    }

    fun closeCachedPhoto() {
        _uiState.value = _uiState.value.copy(openedPhoto = null)
    }

    fun reportIncorrectEntranceOffline(
        reportType: String = "INCORRECT_ENTRANCE",
        description: String,
        actionSuffix: String = clockMs().toString()
    ) {
        val bundleMgr = offlineBundleManager ?: return
        val state = _uiState.value
        val assignment = state.selectedAssignment ?: return
        scope.launch {
            val entry = bundleMgr.queueIncorrectEntranceReport(
                deliveryId = assignment.id,
                buildingId = state.destinationDetail?.buildingId,
                entranceId = state.selectedEntranceId,
                reportType = reportType,
                description = description,
                actionSuffix = actionSuffix
            )
            _uiState.value = _uiState.value.copy(
                lastFeedbackQueuedMessage = "Incorrect entrance report queued (${entry.idempotencyKey.take(8)})"
            )
            if (state.networkConnectivityLevel == NetworkConnectivityLevel.ONLINE && offlineSyncEngine != null) {
                offlineSyncEngine.processPendingOutbox()
            }
        }
    }

    fun syncOfflineOutboxNow() {
        val engine = offlineSyncEngine ?: return
        scope.launch {
            engine.processPendingOutbox()
            recomputeSyncState()
        }
    }

    fun openDeliveryChat() {
        val state = _uiState.value
        val assignment = state.selectedAssignment ?: return
        val commRepo = communicationRepository ?: return
        val returnTo = if (state.currentScreen == DeliveryNavScreen.DELIVERY_CHAT) {
            state.chatReturnScreen
        } else {
            state.currentScreen
        }
        _uiState.value = state.copy(
            currentScreen = DeliveryNavScreen.DELIVERY_CHAT,
            chatReturnScreen = returnTo,
            isLoading = true,
            errorMessage = null
        )

        scope.launch {
            runCatching {
                val conv = commRepo.getOrCreateConversation(
                    deliveryId = assignment.id,
                    customerId = assignment.customerId,
                    deliveryPartnerId = assignment.deliveryPartnerId ?: assignment.customerId,
                    customerLanguage = "en",
                    partnerLanguage = preferredPartnerLanguage
                )
                val history = commRepo.listMessages(conv.id)
                val entrance = state.entrances.firstOrNull { it.id == state.selectedEntranceId }
                val templates = runCatching {
                    commRepo.fetchTemplates(
                        language = preferredPartnerLanguage,
                        landmark = state.destinationDetail?.name,
                        entranceName = entrance?.name,
                        gateNumber = entrance?.name,
                        flatNumber = state.destinationDetail?.flatNumber
                    )
                }.getOrDefault(emptyList())
                Triple(conv, history, templates)
            }.onSuccess { (conv, history, templates) ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    chatConversation = conv,
                    chatMessages = history,
                    chatTemplates = templates
                )
                connectChatSocket(conv.id, commRepo)
                history.filter { it.senderRole == "CUSTOMER" && it.deliveryStatus != "READ" }
                    .forEach { msg -> runCatching { commRepo.updateMessageStatus(msg.id, "READ") } }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Unable to open delivery chat"
                )
            }
        }
    }

    private fun connectChatSocket(conversationId: String, commRepo: CommunicationRepository) {
        runCatching { chatWsConnection?.close() }
        chatWsConnection = commRepo.connectWebSocket(
            conversationId = conversationId,
            onMessage = { incoming ->
                val current = _uiState.value.chatMessages
                val updated = if (current.any { it.id == incoming.id }) {
                    current.map { if (it.id == incoming.id) incoming else it }
                } else {
                    current + incoming
                }
                _uiState.value = _uiState.value.copy(chatMessages = updated)
                if (incoming.senderRole == "CUSTOMER" && incoming.deliveryStatus != "READ") {
                    scope.launch { runCatching { commRepo.updateMessageStatus(incoming.id, "READ") } }
                }
            },
            onStatus = { statusUpdate ->
                _uiState.value = _uiState.value.copy(
                    chatMessages = _uiState.value.chatMessages.map { msg ->
                        if (msg.id == statusUpdate.messageId) {
                            msg.copy(deliveryStatus = statusUpdate.deliveryStatus)
                        } else {
                            msg
                        }
                    }
                )
            },
            onConnectionChange = { status ->
                _uiState.value = _uiState.value.copy(chatWsStatus = status)
            }
        )
    }

    fun closeDeliveryChat() {
        runCatching { chatWsConnection?.close() }
        chatWsConnection = null
        _uiState.value = _uiState.value.copy(
            currentScreen = _uiState.value.chatReturnScreen,
            chatWsStatus = WebSocketConnectionStatus.DISCONNECTED
        )
    }

    fun updateChatDraft(text: String, templateKey: String? = null) {
        _uiState.value = _uiState.value.copy(
            chatDraftText = text,
            chatSelectedTemplateKey = templateKey
        )
    }

    fun sendChatMessage(overrideText: String? = null, overrideTemplateKey: String? = null) {
        val state = _uiState.value
        val conv = state.chatConversation ?: return
        val commRepo = communicationRepository ?: return
        val text = (overrideText ?: state.chatDraftText).trim()
        if (text.isEmpty()) return

        val entities = listOfNotNull(
            state.destinationDetail?.name,
            state.entrances.firstOrNull { it.id == state.selectedEntranceId }?.name,
            state.destinationDetail?.flatNumber
        ).filter { it.isNotBlank() }

        scope.launch {
            runCatching {
                commRepo.sendMessage(
                    conversationId = conv.id,
                    originalText = text,
                    sourceLanguage = conv.partnerLanguage,
                    targetLanguage = conv.customerLanguage,
                    preserveEntities = entities,
                    templateKey = overrideTemplateKey ?: state.chatSelectedTemplateKey,
                    clientMessageId = "partner-${clockMs()}-${text.hashCode()}"
                )
            }.onSuccess { sent ->
                val current = _uiState.value.chatMessages
                val merged = if (current.any { it.id == sent.id }) current else current + sent
                _uiState.value = _uiState.value.copy(
                    chatMessages = merged,
                    chatDraftText = if (overrideText == null) "" else _uiState.value.chatDraftText,
                    chatSelectedTemplateKey = if (overrideText == null) null else _uiState.value.chatSelectedTemplateKey,
                    errorMessage = null
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    errorMessage = err.message ?: "Failed to send chat message"
                )
            }
        }
    }

    fun requestMicrophonePrivacyPrompt() {
        _uiState.value = _uiState.value.copy(
            showMicPrivacyDisclosure = true,
            chatVoiceFallbackMessage = null
        )
    }

    fun dismissMicPrivacyDisclosure() {
        _uiState.value = _uiState.value.copy(
            showMicPrivacyDisclosure = false,
            chatVoiceFallbackMessage = "Switched to text-only input."
        )
    }

    fun onMicrophonePermissionResult(
        granted: Boolean,
        inMemoryAudioBytes: ByteArray? = null
    ) {
        if (!granted) {
            _uiState.value = _uiState.value.copy(
                showMicPrivacyDisclosure = false,
                recordAudioGranted = false,
                chatVoiceFallbackMessage = "RECORD_AUDIO permission declined. Switched to text-only fallback."
            )
            return
        }

        val state = _uiState.value
        val conv = state.chatConversation
        val commRepo = communicationRepository
        _uiState.value = state.copy(
            showMicPrivacyDisclosure = false,
            recordAudioGranted = true,
            chatVoiceFallbackMessage = null
        )

        if (commRepo == null || conv == null) {
            _uiState.value = _uiState.value.copy(
                chatVoiceFallbackMessage = "Chat session not connected; please type your message."
            )
            return
        }

        // Process short voice bytes strictly in-memory without writing local audio files
        val buffer = inMemoryAudioBytes
            ?: "MOCK_SPEECH:${conv.partnerLanguage}:I have arrived at ${state.entrances.firstOrNull { it.id == state.selectedEntranceId }?.name ?: "Gate 3"}".toByteArray()

        scope.launch {
            val result = commRepo.speechTranslateInMemory(
                audioBytes = buffer,
                targetLanguage = conv.customerLanguage,
                sourceLanguage = conv.partnerLanguage,
                preserveEntities = listOfNotNull(
                    state.entrances.firstOrNull { it.id == state.selectedEntranceId }?.name
                )
            )
            if (result.textFallbackRequired || result.originalText.isNullOrBlank()) {
                _uiState.value = _uiState.value.copy(
                    chatVoiceFallbackMessage = result.fallbackReason
                        ?: "Voice translation unavailable; please send text message."
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    chatDraftText = result.originalText,
                    chatVoiceFallbackMessage = null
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
        runCatching { chatWsConnection?.close() }
        navigationEngine.stopNavigation()
        locationCoordinator?.stopTracking()
    }
}
