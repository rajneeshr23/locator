package com.locator.delivery.navigation

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.locator.delivery.BuildConfig
import com.locator.delivery.communication.CommunicationApiClient
import com.locator.delivery.offline.AndroidConnectivityObserver
import com.locator.delivery.offline.MapboxOfflinePackageManager
import com.locator.delivery.offline.OfflineBundleManager
import com.locator.delivery.offline.OfflineDatabase
import com.locator.delivery.offline.OfflineSyncEngine
import com.locator.delivery.offline.WorkManagerOfflineScheduler
import java.io.File

class DeliveryNavigationActivity : ComponentActivity() {

    private var activeViewModel: DeliveryNavigationViewModel? = null
    private var connectivityObserver: AndroidConnectivityObserver? = null

    private val recordAudioLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        activeViewModel?.onMicrophonePermissionResult(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra(EXTRA_ACCESS_TOKEN)
        val repository = DeliveryNavigationApiClient(
            baseApiUrl = BuildConfig.LOCATOR_API_BASE_URL,
            accessTokenProvider = { token }
        )
        val engine = if (BuildConfig.MAPBOX_ACCESS_TOKEN.isNotBlank()) {
            MapboxNavigationSdkAdapter(applicationContext)
        } else {
            LocatorTurnByTurnEngine()
        }
        val offlineDb = OfflineDatabase.createPersistent(applicationContext)
        val mapPackageManager = MapboxOfflinePackageManager()
        val connObserver = AndroidConnectivityObserver(applicationContext).also {
            connectivityObserver = it
        }
        val scheduler = WorkManagerOfflineScheduler(applicationContext)
        val bundleManager = OfflineBundleManager(
            database = offlineDb,
            mapPackageManager = mapPackageManager,
            photoStorageDir = File(filesDir, "offline_photos"),
            baseApiUrl = BuildConfig.LOCATOR_API_BASE_URL,
            accessTokenProvider = { token },
            syncScheduler = scheduler
        )
        val syncEngine = OfflineSyncEngine(
            syncOutboxDao = offlineDb.syncOutboxDao(),
            baseApiUrl = BuildConfig.LOCATOR_API_BASE_URL,
            accessTokenProvider = { token }
        )
        val commRepo = CommunicationApiClient(
            baseApiUrl = BuildConfig.LOCATOR_API_BASE_URL,
            accessTokenProvider = { token }
        )
        val vm = DeliveryNavigationViewModel(
            repository = repository,
            navigationEngine = engine,
            offlineBundleManager = bundleManager,
            offlineMapManager = mapPackageManager,
            connectivityObserver = connObserver,
            offlineSyncEngine = syncEngine,
            communicationRepository = commRepo
        )
        activeViewModel = vm
        vm.loadAssignments()

        setContent {
            MaterialTheme {
                val state by vm.uiState.collectAsState()
                DeliveryPartnerNavigationRoot(
                    state = state,
                    onRefreshAssignments = vm::loadAssignments,
                    onSelectAssignment = vm::selectAssignment,
                    onSelectEntrance = vm::selectEntrance,
                    onSelectHandover = vm::selectHandoverPoint,
                    onSelectProfile = vm::selectProfile,
                    onPreviewRoute = vm::loadRoutePreview,
                    onSelectAlternative = vm::selectAlternative,
                    onStartNavigation = vm::startTurnByTurnNavigation,
                    onRecalculate = {
                        state.activeRoute?.let { route ->
                            vm.triggerRouteRecalculation(route, state.currentLocation, "Manual recalculation")
                        }
                    },
                    onMarkArrived = vm::markArrivedAtGate,
                    onCompleteDelivery = { vm.completeActiveDelivery(null) },
                    onBackTo = vm::navigateBackTo,
                    onDownloadOfflineBundle = { vm.downloadOfflineBundle() },
                    onCancelOfflineDownload = vm::cancelOfflineDownload,
                    onRetryOfflineDownload = { vm.retryOfflineDownload() },
                    onEvictOfflineCache = { vm.evictOfflineBundle() },
                    onOpenCachedPhoto = vm::openCachedPhoto,
                    onDismissCachedPhoto = vm::closeCachedPhoto,
                    onReportIncorrectEntrance = { desc ->
                        vm.reportIncorrectEntranceOffline(description = desc)
                    },
                    onSyncOutboxNow = vm::syncOfflineOutboxNow,
                    onOpenChat = vm::openDeliveryChat,
                    onCloseChat = vm::closeDeliveryChat,
                    onChatDraftChange = vm::updateChatDraft,
                    onSendChatMessage = { vm.sendChatMessage() },
                    onRequestMicVoice = vm::requestMicrophonePrivacyPrompt,
                    onConfirmMicConsent = { recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onDismissMicConsent = vm::dismissMicPrivacyDisclosure
                )
            }
        }
    }

    override fun onDestroy() {
        connectivityObserver?.unregister()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ACCESS_TOKEN = "extra_access_token"
    }
}
