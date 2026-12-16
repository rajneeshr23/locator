package com.locator.delivery.location

import android.Manifest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocationBatchUploaderAndCoordinatorTest {

    private lateinit var mockWebServer: MockWebServer

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun `uploader sends RS256 bearer token correlation header and batch payload`() = runTest {
        mockWebServer.enqueue(MockResponse().setResponseCode(202).setBody("{}"))
        val uploader = LocationBatchUploader(
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "rs256-jwt-token" },
            correlationIdFactory = { "corr-1234" }
        )

        val deliveryId = "11111111-1111-1111-1111-111111111111"
        val obs = CollectedObservation(
            coordinate = CoordinateSample(12.9716, 77.5946, 8.5),
            speedMps = 2.4,
            bearingDegrees = 180.0,
            source = LocationSource.FUSED,
            recordedAtEpochMs = 1_797_400_000_000L
        )

        val result = uploader.uploadBatch(deliveryId, listOf(obs))
        assertTrue(result.isSuccess)

        val recorded = mockWebServer.takeRequest()
        assertEquals("/api/v1/locations/updates", recorded.path)
        assertEquals("Bearer rs256-jwt-token", recorded.getHeader("Authorization"))
        assertEquals("corr-1234", recorded.getHeader("X-Correlation-Id"))

        val json = JSONObject(recorded.body.readUtf8())
        assertEquals(deliveryId, json.getString("deliveryId"))
        assertEquals(1, json.getJSONArray("observations").length())
    }

    @Test
    fun `coordinator filters poor GPS accepts dead reckoning hints during dropout and throttles batches`() = runTest {
        var nowMs = 1_797_400_000_000L
        mockWebServer.enqueue(MockResponse().setResponseCode(202).setBody("{}"))

        val uploader = LocationBatchUploader(
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "rs256-jwt-token" }
        )
        val grantedPermissions = setOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.FOREGROUND_SERVICE_LOCATION
        )
        val permManager = LocationPermissionManager(
            sdkIntProvider = { 34 },
            permissionChecker = { it in grantedPermissions }
        )
        val gpsFlow = MutableSharedFlow<RawGpsFix>()
        val coordinator = DeliveryLocationCoordinator(
            permissionManager = permManager,
            locationStreamSource = object : LocationStreamSource {
                override fun observeFixes(config: SamplingConfig) = gpsFlow
            },
            sensorSource = object : DeadReckoningSensorSource {
                override fun observeCues() = flowOf<DeadReckoningCue>()
            },
            uploader = uploader,
            batteryStatusProvider = { BatteryStatus(percent = 75, isCharging = false) },
            clockMs = { nowMs }
        )

        val deliveryId = "22222222-2222-2222-2222-222222222222"

        // Stale fix rejected
        coordinator.handleRawGpsFix(
            deliveryId,
            RawGpsFix(12.9716, 77.5946, 5.0, 1.5, 90.0, LocationSource.GNSS, nowMs - 200_000L)
        )
        assertEquals(1, coordinator.telemetry.value.rejectedFixCount)

        // Healthy GPS fix buffered (not uploaded immediately while batch size < 5)
        coordinator.handleRawGpsFix(
            deliveryId,
            RawGpsFix(12.9716, 77.5946, 6.0, 1.5, 90.0, LocationSource.FUSED, nowMs)
        )
        assertEquals(1, coordinator.telemetry.value.bufferedCount)
        assertEquals(0, coordinator.telemetry.value.uploadedBatchCount)

        // Simulate GPS degradation 10s later -> step/compass dead-reckoning cue accepted & triggers age flush
        nowMs += 10_000L
        coordinator.handleDeadReckoningCue(
            deliveryId,
            DeadReckoningCue(stepCountDelta = 3, headingDegrees = 85.0, estimatedSpeedMps = 1.2, recordedAtEpochMs = nowMs)
        )

        assertEquals(1, coordinator.telemetry.value.deadReckoningFallbackCount)
        assertEquals(1, coordinator.telemetry.value.uploadedBatchCount)
        assertEquals(0, coordinator.telemetry.value.bufferedCount)

        val uploadedJson = JSONObject(mockWebServer.takeRequest().body.readUtf8())
        val items = uploadedJson.getJSONArray("observations")
        assertEquals(2, items.length())
        assertEquals("DEAD_RECKONING", items.getJSONObject(1).getString("source"))
        assertEquals(3, items.getJSONObject(1).getInt("stepCountDelta"))
        assertFalse(coordinator.telemetry.value.latestObservation == null)
    }
}
