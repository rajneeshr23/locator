package com.locator.delivery.offline

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.locator.delivery.location.CoordinateSample
import com.locator.delivery.navigation.DeliveryNavScreen
import com.locator.delivery.navigation.DeliveryNavigationApiClient
import com.locator.delivery.navigation.DeliveryNavigationViewModel
import com.locator.delivery.navigation.LocatorTurnByTurnEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineEndToEndWorkflowTest {

    private lateinit var context: Context
    private lateinit var mockWebServer: MockWebServer
    private lateinit var database: OfflineDatabase
    private lateinit var photoDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        mockWebServer = MockWebServer()
        mockWebServer.start()
        database = OfflineDatabase.createInMemory(context)
        photoDir = File(context.cacheDir, "e2e_offline_photos_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        photoDir.deleteRecursively()
        mockWebServer.shutdown()
    }

    private suspend fun waitUntil(timeoutMs: Long = 5000L, condition: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(15L)
        }
        assertTrue("Condition was not met within ${timeoutMs}ms", condition())
    }

    @Test
    fun `9-step airplane mode workflow caches downloads handles off-route warnings reads photos offline and syncs on reconnect`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val deliveryId = "11111111-1111-1111-1111-111111111111"
            val destId = "22222222-2222-2222-2222-222222222222"
            val bldId = "33333333-3333-3333-3333-333333333333"
            val entId = "44444444-4444-4444-4444-444444444444"
            val hpId = "55555555-5555-5555-5555-555555555555"
            val mediaId = "66666666-6666-6666-6666-666666666666"
            val fakeJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 10, 20, 30, 40)

            val base = mockWebServer.url("/api/v1").toString()
            val connectivityObserver = MutableConnectivityObserver(NetworkConnectivityLevel.ONLINE)
            val mapManager = MapboxOfflinePackageManager(stepDelayMs = 0L)
            val repo = DeliveryNavigationApiClient(
                baseApiUrl = base,
                accessTokenProvider = { "partner-jwt" }
            )
            val bundleMgr = OfflineBundleManager(
                database = database,
                mapPackageManager = mapManager,
                photoStorageDir = photoDir,
                baseApiUrl = base,
                accessTokenProvider = { "partner-jwt" }
            )
            val syncEngine = OfflineSyncEngine(
                syncOutboxDao = database.syncOutboxDao(),
                baseApiUrl = base,
                accessTokenProvider = { "partner-jwt" }
            )
            val viewModel = DeliveryNavigationViewModel(
                repository = repo,
                navigationEngine = LocatorTurnByTurnEngine(offRouteThresholdMeters = 40.0, arrivalRadiusMeters = 25.0),
                customScope = scope,
                offlineBundleManager = bundleMgr,
                offlineMapManager = mapManager,
                connectivityObserver = connectivityObserver,
                offlineSyncEngine = syncEngine
            )

            // Step 1a: Load assignments & destination details while online
            mockWebServer.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"items":[{"id":"$deliveryId","destinationId":"$destId","customerId":"cust-1","deliveryPartnerId":"partner-1","status":"ASSIGNED"}]}"""
                )
            )
            viewModel.loadAssignments()
            waitUntil { viewModel.uiState.value.assignments.size == 1 }
            assertEquals(SyncConnectivityState.ONLINE, viewModel.uiState.value.syncConnectivityState)

            mockWebServer.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "id":"$destId",
                      "name":"Horizon Residency",
                      "address":"Sector 14",
                      "buildingId":"$bldId",
                      "buildingName":"Tower C",
                      "tower":"C",
                      "floor":"5",
                      "flatNumber":"504",
                      "landmarkNotes":"Blue signboard near gate",
                      "coordinate":{"latitude":12.9716,"longitude":77.5946,"accuracyMeters":5.0},
                      "preferredEntranceId":"$entId",
                      "preferredHandoverPointId":"$hpId",
                      "verificationStatus":"VERIFIED"
                    }
                    """.trimIndent()
                )
            )
            mockWebServer.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "building":{"id":"$bldId","name":"Tower C"},
                      "entrances":[{"id":"$entId","buildingId":"$bldId","name":"North Gate","entranceType":"MAIN_GATE","coordinate":{"latitude":12.9718,"longitude":77.5948,"accuracyMeters":5.0},"verificationStatus":"VERIFIED","restricted":false}],
                      "handoverPoints":[{"id":"$hpId","buildingId":"$bldId","name":"Lobby Desk","pointType":"SECURITY_CABIN","coordinate":{"latitude":12.9717,"longitude":77.5947,"accuracyMeters":5.0},"verificationStatus":"VERIFIED","accessible":true,"navigationInstructions":"Stop at reception window"}]
                    }
                    """.trimIndent()
                )
            )
            mockWebServer.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "recommendationId":"rec-e2e",
                      "deliveryId":"$deliveryId",
                      "destinationId":"$destId",
                      "recommendedHandoverPointId":"$hpId",
                      "customerPreferenceOverridden":false,
                      "candidates":[]
                    }
                    """.trimIndent()
                )
            )
            viewModel.selectAssignment(viewModel.uiState.value.assignments.first())
            waitUntil { viewModel.uiState.value.currentScreen == DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT }

            // Step 1b: Route preview
            mockWebServer.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"selectionId":"sel-1","deliveryId":"$deliveryId","destinationId":"$destId","handoverPointId":"$hpId","overrideCustomerPreference":false}"""
                )
            )
            mockWebServer.enqueue(
                MockResponse().setResponseCode(201).setBody(
                    """
                    {
                      "id":"route-e2e",
                      "deliveryId":"$deliveryId",
                      "destinationId":"$destId",
                      "targetEntranceId":"$entId",
                      "targetHandoverPointId":"$hpId",
                      "provider":"MOCK",
                      "profile":"TWO_WHEELER",
                      "origin":{"latitude":12.9680,"longitude":77.5900,"accuracyMeters":5.0},
                      "destination":{"latitude":12.9717,"longitude":77.5947,"accuracyMeters":4.0},
                      "distanceMeters":520.0,
                      "durationSeconds":140,
                      "encodedPolyline":"e2e_poly",
                      "instructions":["Head north on Main Ave","Stop at North Gate Lobby Desk"],
                      "steps":[
                        {"instruction":"Head north on Main Ave","distanceMeters":350.0,"durationSeconds":90,"maneuverType":"turn","maneuverModifier":"left","streetName":"Main Ave","location":{"latitude":12.9695,"longitude":77.5920}},
                        {"instruction":"Stop at North Gate Lobby Desk","distanceMeters":170.0,"durationSeconds":50,"maneuverType":"arrive","streetName":"North Gate","location":{"latitude":12.9717,"longitude":77.5947}}
                      ],
                      "alternatives":[],
                      "lastFiftyMetersGuidance":{
                        "buildingName":"Tower C",
                        "entranceName":"North Gate",
                        "entranceVerificationStatus":"VERIFIED",
                        "handoverPointName":"Lobby Desk",
                        "handoverInstructions":"Check in at guard desk",
                        "accessPathInstructions":["Walk straight past boom barrier"]
                      }
                    }
                    """.trimIndent()
                )
            )
            viewModel.loadRoutePreview()
            waitUntil { viewModel.uiState.value.currentScreen == DeliveryNavScreen.ROUTE_PREVIEW }

            // Step 1c: Download full offline destination bundle
            mockWebServer.enqueue(
                MockResponse().setBody(
                    """[{"suggestedInstruction":"Look for blue gate signboard #14","description":"Two-wheeler bay adjacent to booth","confidence":0.94}]"""
                )
            )
            mockWebServer.enqueue(
                MockResponse().setBody(
                    """{"translatedText":"मैं नॉर्थ गेट लॉबी डेस्क पर पहुँच गया हूँ।"}"""
                )
            )
            val photoUrl = mockWebServer.url("/minio/entrance-photo.jpg").toString()
            mockWebServer.enqueue(
                MockResponse().setBody(
                    """[{"id":"$mediaId","category":"ENTRANCE","contentType":"image/jpeg","description":"North Gate Photo","downloadUrl":"$photoUrl"}]"""
                )
            )
            mockWebServer.enqueue(MockResponse().setBody(Buffer().write(fakeJpegBytes)))

            viewModel.downloadOfflineBundle(preferredLanguage = "hi", includeNavigationTiles = false)
            waitUntil {
                viewModel.uiState.value.cachedBundle != null &&
                    !viewModel.uiState.value.isLoading &&
                    (viewModel.uiState.value.storageUsage?.totalBytes ?: 0L) > 0L &&
                    viewModel.uiState.value.offlineTileProgress?.status == OfflineTileDownloadStatus.COMPLETED
            }
            val downloadedState = viewModel.uiState.value
            assertNotNull(downloadedState.cachedBundle)
            assertEquals(CacheFreshnessStatus.FRESH, downloadedState.offlineFreshnessStatus)
            assertEquals(100, downloadedState.offlineTileProgress?.progressPercent)
            assertTrue((downloadedState.storageUsage?.totalBytes ?: 0L) > 0L)

            // Step 2: Start turn-by-turn navigation while online
            mockWebServer.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"id":"$deliveryId","destinationId":"$destId","customerId":"cust-1","deliveryPartnerId":"partner-1","status":"EN_ROUTE"}"""
                )
            )
            viewModel.startTurnByTurnNavigation()
            waitUntil {
                viewModel.uiState.value.currentScreen == DeliveryNavScreen.ACTIVE_NAVIGATION &&
                    viewModel.uiState.value.selectedAssignment?.status == "EN_ROUTE"
            }

            // Drain all online requests so takeRequest() captures the offline->online sync request cleanly
            val onlineRequestCount = mockWebServer.requestCount
            repeat(onlineRequestCount) { mockWebServer.takeRequest() }

            // Step 3: Enable airplane mode / disable connectivity -> OFFLINE
            connectivityObserver.setLevel(NetworkConnectivityLevel.OFFLINE)
            waitUntil { viewModel.uiState.value.syncConnectivityState == SyncConnectivityState.OFFLINE }

            // Step 4: Continue offline navigation + verify explicit off-route recalculation warning
            viewModel.onNavigationLocationTick(CoordinateSample(12.9695, 77.5920, 5.0))
            assertFalse(viewModel.uiState.value.progress.offRouteDetected)

            viewModel.onNavigationLocationTick(CoordinateSample(12.9900, 77.6200, 6.0))
            assertTrue(viewModel.uiState.value.progress.offRouteDetected)
            assertEquals(0, viewModel.uiState.value.recalculationCount)
            assertTrue(
                viewModel.uiState.value.offlineCapabilityWarning
                    ?.contains("do not include offline navigation routing tiles", ignoreCase = true) == true
            )

            // Step 5: Open cached reference photograph offline + verify SHA-256 checksum
            viewModel.openCachedPhoto(mediaId)
            waitUntil { viewModel.uiState.value.openedPhoto != null }
            val openedPhoto = viewModel.uiState.value.openedPhoto
            assertArrayEquals(fakeJpegBytes, openedPhoto?.bytes)
            assertTrue(openedPhoto?.checksumVerified == true)
            assertFalse(openedPhoto?.isExpired == true)

            // Step 6: View cached visual & translated instructions offline
            val offlineBundle = viewModel.uiState.value.cachedBundle!!
            assertTrue(offlineBundle.visualInstructions.any { it.contains("blue gate signboard #14") })
            assertEquals(
                "मैं नॉर्थ गेट लॉबी डेस्क पर पहुँच गया हूँ।",
                offlineBundle.translatedTemplates["arrived_hi"]
            )

            // Step 7: Record IncorrectEntranceReported feedback offline + verify deduplication
            viewModel.reportIncorrectEntranceOffline(
                description = "Gate closed for construction; use South Gate",
                actionSuffix = "airplane-report-1"
            )
            viewModel.reportIncorrectEntranceOffline(
                description = "Gate closed for construction; use South Gate",
                actionSuffix = "airplane-report-1"
            )
            waitUntil { viewModel.uiState.value.outboxItems.size == 1 }
            assertEquals(1, database.syncOutboxDao().listForDelivery(deliveryId).size)
            assertEquals(OutboxSyncStatus.PENDING.name, database.syncOutboxDao().listForDelivery(deliveryId).first().status)

            // Step 8: Transition via LIMITED_CONNECTIVITY (shows SYNC_PENDING) -> ONLINE
            connectivityObserver.setLevel(NetworkConnectivityLevel.LIMITED_CONNECTIVITY)
            waitUntil { viewModel.uiState.value.syncConnectivityState == SyncConnectivityState.SYNC_PENDING }

            // Step 9: Restoring ONLINE automatically triggers sync -> SYNCED + idempotency verified
            mockWebServer.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"rep-1","status":"OPEN"}"""))
            connectivityObserver.setLevel(NetworkConnectivityLevel.ONLINE)

            waitUntil { viewModel.uiState.value.syncConnectivityState == SyncConnectivityState.SYNCED }
            val syncedRows = database.syncOutboxDao().listForDelivery(deliveryId)
            assertEquals(1, syncedRows.size)
            assertEquals(OutboxSyncStatus.SYNCED.name, syncedRows.first().status)

            assertEquals(onlineRequestCount + 1, mockWebServer.requestCount)
            val syncReq = mockWebServer.takeRequest()
            assertEquals("/api/v1/feedback/location-report", syncReq.path)
            assertEquals(syncedRows.first().idempotencyKey, syncReq.getHeader("X-Idempotency-Key"))
            assertEquals(syncedRows.first().correlationId, syncReq.getHeader("X-Correlation-Id"))

            // Triggering manual sync again causes zero duplicate submissions
            val countAfterFirstSync = mockWebServer.requestCount
            viewModel.syncOfflineOutboxNow()
            Thread.sleep(50L)
            assertEquals(countAfterFirstSync, mockWebServer.requestCount)
        } finally {
            scope.cancel()
        }
    }
}
