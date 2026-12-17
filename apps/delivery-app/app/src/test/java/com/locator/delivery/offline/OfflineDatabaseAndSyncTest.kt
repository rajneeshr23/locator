package com.locator.delivery.offline

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.locator.delivery.location.CoordinateSample
import com.locator.delivery.navigation.DestinationDetail
import com.locator.delivery.navigation.EntranceOption
import com.locator.delivery.navigation.HandoverPointOption
import com.locator.delivery.navigation.LastFiftyMetersGuidance
import com.locator.delivery.navigation.ManeuverStep
import com.locator.delivery.navigation.NavigationRoute
import com.locator.delivery.navigation.TravelProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineDatabaseAndSyncTest {

    private lateinit var context: Context
    private lateinit var mockWebServer: MockWebServer
    private lateinit var database: OfflineDatabase
    private lateinit var photoDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        mockWebServer = MockWebServer()
        mockWebServer.start()
        database = OfflineDatabase.createInMemory(context)
        photoDir = File(context.cacheDir, "test_offline_photos_${System.nanoTime()}").apply { mkdirs() }
        OfflineOutboxSyncWorker.overrideDatabaseForTests = database
        OfflineOutboxSyncWorker.overrideTokenProviderForTests = { "test-jwt-token" }
        OfflineOutboxSyncWorker.overrideBaseUrlForTests = mockWebServer.url("/api/v1").toString()
    }

    @After
    fun tearDown() {
        OfflineOutboxSyncWorker.overrideDatabaseForTests = null
        OfflineOutboxSyncWorker.overrideTokenProviderForTests = null
        OfflineOutboxSyncWorker.overrideBaseUrlForTests = null
        database.close()
        photoDir.deleteRecursively()
        mockWebServer.shutdown()
    }

    @Test
    fun `room schema migration 1 to 2 preserves cached bundles and adds visual confidence column`() = runBlocking {
        val dbFile = context.getDatabasePath("migration_test_${System.nanoTime()}.db")
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { v1 ->
            v1.execSQL(
                """
                CREATE TABLE IF NOT EXISTS cached_delivery_bundles (
                    delivery_id TEXT NOT NULL PRIMARY KEY,
                    destination_id TEXT NOT NULL,
                    destination_name TEXT NOT NULL,
                    address TEXT NOT NULL,
                    building_name TEXT,
                    tower TEXT,
                    floor TEXT,
                    flat_number TEXT,
                    landmark_notes TEXT,
                    entrance_id TEXT,
                    entrance_name TEXT,
                    entrance_verification_status TEXT,
                    handover_point_id TEXT,
                    handover_point_name TEXT,
                    handover_instructions TEXT,
                    handover_verification_status TEXT,
                    target_latitude REAL NOT NULL,
                    target_longitude REAL NOT NULL,
                    route_id TEXT NOT NULL,
                    route_provider TEXT NOT NULL,
                    route_profile TEXT NOT NULL,
                    route_distance_meters REAL NOT NULL,
                    route_duration_seconds INTEGER NOT NULL,
                    route_encoded_polyline TEXT NOT NULL,
                    route_steps_json TEXT NOT NULL,
                    visual_instructions_json TEXT NOT NULL,
                    translated_templates_json TEXT NOT NULL,
                    map_tile_region_id TEXT,
                    map_tile_ready INTEGER NOT NULL,
                    navigation_tiles_ready INTEGER NOT NULL,
                    map_tile_bytes INTEGER NOT NULL,
                    downloaded_at_epoch_ms INTEGER NOT NULL,
                    expires_at_epoch_ms INTEGER NOT NULL,
                    bundle_byte_size INTEGER NOT NULL
                )
                """.trimIndent()
            )
            v1.execSQL(
                """
                CREATE TABLE IF NOT EXISTS cached_reference_photos (
                    media_id TEXT NOT NULL PRIMARY KEY,
                    delivery_id TEXT NOT NULL,
                    destination_id TEXT NOT NULL,
                    category TEXT NOT NULL,
                    local_file_path TEXT NOT NULL,
                    sha256_checksum TEXT NOT NULL,
                    mime_type TEXT NOT NULL,
                    caption TEXT,
                    byte_size INTEGER NOT NULL,
                    downloaded_at_epoch_ms INTEGER NOT NULL,
                    expires_at_epoch_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            v1.execSQL(
                """
                CREATE TABLE IF NOT EXISTS sync_outbox (
                    id TEXT NOT NULL PRIMARY KEY,
                    idempotency_key TEXT NOT NULL,
                    correlation_id TEXT NOT NULL,
                    delivery_id TEXT NOT NULL,
                    mutation_type TEXT NOT NULL,
                    endpoint_path TEXT NOT NULL,
                    http_method TEXT NOT NULL,
                    payload_json TEXT NOT NULL,
                    status TEXT NOT NULL,
                    retry_count INTEGER NOT NULL,
                    last_http_status INTEGER,
                    conflict_reason TEXT,
                    created_at_epoch_ms INTEGER NOT NULL,
                    updated_at_epoch_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            v1.execSQL("CREATE INDEX IF NOT EXISTS index_cached_reference_photos_delivery_id ON cached_reference_photos (delivery_id)")
            v1.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sync_outbox_idempotency_key ON sync_outbox (idempotency_key)")
            v1.execSQL("CREATE INDEX IF NOT EXISTS index_sync_outbox_status_created_at_epoch_ms ON sync_outbox (status, created_at_epoch_ms)")
            v1.execSQL(
                """
                INSERT INTO cached_delivery_bundles (
                    delivery_id, destination_id, destination_name, address,
                    target_latitude, target_longitude, route_id, route_provider, route_profile,
                    route_distance_meters, route_duration_seconds, route_encoded_polyline,
                    route_steps_json, visual_instructions_json, translated_templates_json,
                    map_tile_region_id, map_tile_ready, navigation_tiles_ready, map_tile_bytes,
                    downloaded_at_epoch_ms, expires_at_epoch_ms, bundle_byte_size
                ) VALUES (
                    'del-mig', 'dest-1', 'Tower A', 'MG Road',
                    12.97, 77.59, 'route-1', 'MOCK', 'TWO_WHEELER',
                    500.0, 90, 'poly', '[]', '["Blue Gate"]', '{"arrived_en":"Arrived"}',
                    'delivery-del-mig', 1, 0, 20480,
                    1000, 999999999999, 1024
                )
                """.trimIndent()
            )
            v1.version = 1
        }

        val migratedDb = androidx.room.Room.databaseBuilder(
            context,
            OfflineDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(OfflineDatabase.MIGRATION_1_2)
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()

        try {
            val loaded = migratedDb.bundleDao().getBundle("del-mig")
            assertNotNull(loaded)
            assertEquals("Tower A", loaded?.destinationName)
            assertNull(loaded?.visualCuesConfidence)

            migratedDb.bundleDao().upsertBundle(loaded!!.copy(visualCuesConfidence = 0.91))
            val updated = migratedDb.bundleDao().getBundle("del-mig")
            assertEquals(0.91, updated?.visualCuesConfidence ?: 0.0, 0.001)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `ttl freshness transitions from fresh to stale warning to expired and purges safely`() = runBlocking {
        var nowMs = 1_000_000L
        val ttlMs = 10_000L
        val manager = OfflineBundleManager(
            database = database,
            mapPackageManager = MapboxOfflinePackageManager(stepDelayMs = 1L),
            photoStorageDir = photoDir,
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { null },
            defaultTtlMs = ttlMs,
            clockMs = { nowMs }
        )

        val downloaded = manager.downloadDeliveryBundle(
            deliveryId = "del-ttl",
            destination = sampleDestination(),
            selectedEntrance = sampleEntrance(),
            selectedHandover = sampleHandover(),
            route = sampleRoute("del-ttl"),
            preferredLanguage = "hi"
        )
        assertEquals(CacheFreshnessStatus.FRESH, downloaded.freshnessStatus)

        // Move into final quarter of TTL -> STALE_WARNING
        nowMs = 1_008_000L
        val staleBundle = manager.loadCachedBundle("del-ttl")
        assertEquals(CacheFreshnessStatus.STALE_WARNING, staleBundle?.freshnessStatus)

        // Move past TTL -> EXPIRED
        nowMs = 1_010_500L
        val expiredBundle = manager.loadCachedBundle("del-ttl")
        assertEquals(CacheFreshnessStatus.EXPIRED, expiredBundle?.freshnessStatus)

        val purged = manager.purgeExpiredCache()
        assertEquals(1, purged)
        assertNull(manager.loadCachedBundle("del-ttl"))
    }

    @Test
    fun `offline package manager exposes progress cancel storage breakdown and eviction`() = runBlocking {
        val mapManager = MapboxOfflinePackageManager(stepDelayMs = 20L)
        val regionId = "delivery-cancel-test"
        val bbox = OfflineBoundingBox(12.96, 12.98, 77.58, 77.60)

        val emissions = mutableListOf<OfflineTileProgress>()
        val job = launch {
            mapManager.downloadRegion(regionId, bbox, includeNavigationTiles = false).toList(emissions)
        }
        delay(35L)
        mapManager.cancelDownload(regionId)
        job.join()

        assertTrue(emissions.any { it.status == OfflineTileDownloadStatus.CANCELLED })

        val fastMapManager = MapboxOfflinePackageManager(stepDelayMs = 1L)
        val bundleManager = OfflineBundleManager(
            database = database,
            mapPackageManager = fastMapManager,
            photoStorageDir = photoDir,
            baseApiUrl = "",
            accessTokenProvider = { null }
        )
        bundleManager.downloadDeliveryBundle(
            deliveryId = "del-store",
            destination = sampleDestination(),
            selectedEntrance = sampleEntrance(),
            selectedHandover = sampleHandover(),
            route = sampleRoute("del-store")
        )

        val usage = bundleManager.getStorageUsageBreakdown()
        assertTrue(usage.mapTilesBytes > 0L)
        assertTrue(usage.databaseBytes > 0L)
        assertTrue(usage.totalBytes >= usage.mapTilesBytes + usage.databaseBytes)

        bundleManager.evictDeliveryCache("del-store")
        val afterEvict = bundleManager.getStorageUsageBreakdown()
        assertEquals(0L, afterEvict.totalBytes)
    }

    @Test
    fun `outbox deduplicates idempotency keys and marks 409 conflict as needs review without retry loop`() = runBlocking {
        val manager = OfflineBundleManager(
            database = database,
            mapPackageManager = MapboxOfflinePackageManager(stepDelayMs = 1L),
            photoStorageDir = photoDir,
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "test-jwt-token" }
        )

        val first = manager.queueIncorrectEntranceReport(
            deliveryId = "del-dedup",
            buildingId = "bld-1",
            entranceId = "ent-1",
            reportType = "INCORRECT_ENTRANCE",
            description = "Gate locked",
            actionSuffix = "same-action"
        )
        val duplicate = manager.queueIncorrectEntranceReport(
            deliveryId = "del-dedup",
            buildingId = "bld-1",
            entranceId = "ent-1",
            reportType = "INCORRECT_ENTRANCE",
            description = "Gate locked",
            actionSuffix = "same-action"
        )
        assertEquals(first.idempotencyKey, duplicate.idempotencyKey)
        assertEquals(1, database.syncOutboxDao().listForDelivery("del-dedup").size)

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(409)
                .setBody("""{"message":"Delivery report already reconciled on newer entrance version"}""")
        )

        val syncEngine = OfflineSyncEngine(
            syncOutboxDao = database.syncOutboxDao(),
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "test-jwt-token" }
        )
        val summary = syncEngine.processPendingOutbox()
        assertEquals(1, summary.conflictCount)
        assertEquals(0, summary.syncedCount)

        val updated = database.syncOutboxDao().findByIdempotencyKey(first.idempotencyKey)
        assertEquals(OutboxSyncStatus.CONFLICT_NEEDS_REVIEW.name, updated?.status)
        assertEquals(409, updated?.lastHttpStatus)
        assertTrue(updated?.conflictReason?.contains("newer entrance version") == true)

        // Verify conflicted items are never retried endlessly
        assertTrue(database.syncOutboxDao().listPendingOrRetryable().isEmpty())

        val uiState = deriveSyncConnectivityState(
            networkLevel = NetworkConnectivityLevel.ONLINE,
            pendingCount = 0,
            conflictCount = 1,
            syncedCount = 0
        )
        assertEquals(SyncConnectivityState.CONFLICT_NEEDS_REVIEW, uiState)
    }

    @Test
    fun `workmanager schedules unique connected sync work and worker syncs pending mutation`() = runBlocking {
        val scheduler = WorkManagerOfflineScheduler(context)
        val manager = OfflineBundleManager(
            database = database,
            mapPackageManager = MapboxOfflinePackageManager(stepDelayMs = 1L),
            photoStorageDir = photoDir,
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "test-jwt-token" },
            syncScheduler = scheduler
        )

        val entry = manager.queueHandoverCompleted(
            deliveryId = "del-wm",
            handoverPointId = "hp-1",
            notes = "Handed over at reception"
        )

        val infos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(WorkManagerOfflineScheduler.UNIQUE_SYNC_WORK_NAME)
            .get()
        assertEquals(1, infos.size)
        assertEquals(WorkInfo.State.ENQUEUED, infos[0].state)
        assertEquals(NetworkType.CONNECTED, infos[0].constraints.requiredNetworkType)

        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"COMPLETED"}"""))

        val worker = TestListenableWorkerBuilder<OfflineOutboxSyncWorker>(context).build()
        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), result)

        val recorded = mockWebServer.takeRequest()
        assertEquals("/api/v1/deliveries/del-wm/complete", recorded.path)
        assertEquals(entry.idempotencyKey, recorded.getHeader("X-Idempotency-Key"))
        assertEquals(entry.correlationId, recorded.getHeader("X-Correlation-Id"))

        val syncedRow = database.syncOutboxDao().findByIdempotencyKey(entry.idempotencyKey)
        assertEquals(OutboxSyncStatus.SYNCED.name, syncedRow?.status)
    }

    @Test
    fun `invalid status transition 400 on handover complete moves outbox item to conflict review`() = runBlocking {
        val manager = OfflineBundleManager(
            database = database,
            mapPackageManager = MapboxOfflinePackageManager(stepDelayMs = 1L),
            photoStorageDir = photoDir,
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "test-jwt-token" }
        )
        val entry = manager.queueHandoverCompleted(
            deliveryId = "del-already-done",
            handoverPointId = "hp-1",
            notes = "Retry after reconnect"
        )
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"errorCode":"INVALID_STATUS_TRANSITION","message":"Delivery is already COMPLETED"}""")
        )

        val syncEngine = OfflineSyncEngine(
            syncOutboxDao = database.syncOutboxDao(),
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "test-jwt-token" }
        )
        val summary = syncEngine.processPendingOutbox()
        assertEquals(1, summary.conflictCount)
        val updated = database.syncOutboxDao().findByIdempotencyKey(entry.idempotencyKey)
        assertEquals(OutboxSyncStatus.CONFLICT_NEEDS_REVIEW.name, updated?.status)
        assertEquals(400, updated?.lastHttpStatus)
    }

    private fun sampleDestination() = DestinationDetail(
        id = "dest-1",
        name = "Skyline Apartments",
        address = "100 Feet Road",
        buildingId = "bld-1",
        buildingName = "Skyline Block B",
        tower = "Tower B",
        floor = "4",
        flatNumber = "402",
        landmarkNotes = "Opposite metro pillar 12",
        coordinate = CoordinateSample(12.9716, 77.5946, 5.0),
        preferredEntranceId = "ent-1",
        preferredHandoverPointId = "hp-1"
    )

    private fun sampleEntrance() = EntranceOption(
        id = "ent-1",
        buildingId = "bld-1",
        name = "North Main Gate",
        entranceType = "MAIN_GATE",
        coordinate = CoordinateSample(12.9718, 77.5948, 5.0),
        verificationStatus = "VERIFIED"
    )

    private fun sampleHandover() = HandoverPointOption(
        id = "hp-1",
        buildingId = "bld-1",
        name = "Security Cabin Desk",
        pointType = "SECURITY_CABIN",
        coordinate = CoordinateSample(12.9717, 77.5947, 5.0),
        verificationStatus = "VERIFIED",
        navigationInstructions = "Leave parcel with security supervisor"
    )

    private fun sampleRoute(deliveryId: String) = NavigationRoute(
        id = "route-1",
        deliveryId = deliveryId,
        destinationId = "dest-1",
        targetEntranceId = "ent-1",
        targetHandoverPointId = "hp-1",
        provider = "MOCK",
        profile = TravelProfile.TWO_WHEELER,
        origin = CoordinateSample(12.9680, 77.5900, 5.0),
        destination = CoordinateSample(12.9717, 77.5947, 5.0),
        distanceMeters = 620.0,
        durationSeconds = 180L,
        encodedPolyline = "mock_poly",
        instructions = listOf("Head north toward 100 Feet Road", "Arrive at North Main Gate"),
        steps = listOf(
            ManeuverStep("Head north toward 100 Feet Road", 420.0, 120L, "turn", "left", "100 Feet Rd", CoordinateSample(12.9690, 77.5915, 5.0)),
            ManeuverStep("Arrive at North Main Gate", 200.0, 60L, "arrive", null, "Skyline Gate", CoordinateSample(12.9717, 77.5947, 5.0))
        ),
        alternatives = emptyList(),
        lastFiftyMetersGuidance = LastFiftyMetersGuidance(
            buildingName = "Skyline Block B",
            entranceName = "North Main Gate",
            entranceVerificationStatus = "VERIFIED",
            handoverPointName = "Security Cabin Desk",
            handoverInstructions = "Meet at blue security desk",
            accessPathInstructions = listOf("Keep left past visitor boom barrier")
        )
    )
}
