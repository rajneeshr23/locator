package com.locator.delivery.location

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class BatteryStatus(
    val percent: Int,
    val isCharging: Boolean
)

data class TrackingTelemetry(
    val activeDeliveryId: String? = null,
    val latestObservation: CollectedObservation? = null,
    val currentSamplingConfig: SamplingConfig? = null,
    val bufferedCount: Int = 0,
    val uploadedBatchCount: Int = 0,
    val rejectedFixCount: Int = 0,
    val deadReckoningFallbackCount: Int = 0,
    val lastUploadError: String? = null
)

/**
 * Coordinates runtime permissions, fused GNSS collection, step/compass dead-reckoning hints
 * during degraded GPS periods, battery/movement throttling, and batched uploads.
 */
class DeliveryLocationCoordinator(
    private val permissionManager: LocationPermissionManager,
    private val locationStreamSource: LocationStreamSource,
    private val sensorSource: DeadReckoningSensorSource,
    private val samplingPolicy: AdaptiveSamplingPolicy = AdaptiveSamplingPolicy(),
    private val observationFilter: ObservationFilter = ObservationFilter(),
    private val uploader: LocationUploader,
    private val batteryStatusProvider: () -> BatteryStatus = { BatteryStatus(percent = 100, isCharging = false) },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val bufferMutex = Mutex()
    private val pendingBatch = mutableListOf<CollectedObservation>()
    private val _telemetry = MutableStateFlow(TrackingTelemetry())
    val telemetry: StateFlow<TrackingTelemetry> = _telemetry.asStateFlow()

    private var trackingJob: Job? = null
    private var lastGoodObservation: CollectedObservation? = null
    private var lastBatchFlushMs: Long = 0L

    fun startTracking(deliveryId: String, scope: CoroutineScope): Boolean {
        val perms = permissionManager.evaluateState()
        if (!perms.canTrackForegroundDelivery) {
            _telemetry.value = _telemetry.value.copy(
                lastUploadError = "Foreground location permission is required before tracking delivery $deliveryId"
            )
            return false
        }

        stopTracking()
        lastBatchFlushMs = clockMs()

        val initialConfig = resolveConfig(activeDelivery = true, speedMps = null)
        _telemetry.value = _telemetry.value.copy(
            activeDeliveryId = deliveryId,
            currentSamplingConfig = initialConfig,
            lastUploadError = null
        )

        trackingJob = scope.launch {
            launch {
                locationStreamSource.observeFixes(initialConfig).collect { fix ->
                    handleRawGpsFix(deliveryId, fix)
                }
            }
            launch {
                sensorSource.observeCues().collect { cue ->
                    handleDeadReckoningCue(deliveryId, cue)
                }
            }
        }
        return true
    }

    suspend fun handleRawGpsFix(deliveryId: String, fix: RawGpsFix) {
        val now = clockMs()
        when (
            val outcome = observationFilter.evaluate(
                latitude = fix.latitude,
                longitude = fix.longitude,
                accuracyMeters = fix.accuracyMeters,
                speedMps = fix.speedMps,
                bearingDegrees = fix.bearingDegrees,
                source = fix.source,
                recordedAtEpochMs = fix.recordedAtEpochMs,
                nowEpochMs = now
            )
        ) {
            is FilterOutcome.Rejected -> {
                _telemetry.value = _telemetry.value.copy(
                    rejectedFixCount = _telemetry.value.rejectedFixCount + 1
                )
            }
            is FilterOutcome.Accepted -> {
                val obs = outcome.observation
                if (!obs.poorAccuracyFlag) {
                    lastGoodObservation = obs
                }
                val config = resolveConfig(activeDelivery = true, speedMps = obs.speedMps)
                _telemetry.value = _telemetry.value.copy(
                    latestObservation = obs,
                    currentSamplingConfig = config
                )
                enqueueAndFlushIfNeeded(deliveryId, obs, config, now)
            }
        }
    }

    suspend fun handleDeadReckoningCue(deliveryId: String, cue: DeadReckoningCue) {
        val latest = _telemetry.value.latestObservation
        val anchor = lastGoodObservation ?: return
        val now = clockMs()
        val gpsDegraded = latest == null || latest.poorAccuracyFlag || (now - anchor.recordedAtEpochMs) > 6_000L
        // Keep Android dead-reckoning cues bounded within 45s of last valid GNSS lock.
        if (!gpsDegraded || (now - anchor.recordedAtEpochMs) > 45_000L) {
            return
        }

        val drObservation = CollectedObservation(
            coordinate = CoordinateSample(
                latitude = anchor.coordinate.latitude,
                longitude = anchor.coordinate.longitude,
                accuracyMeters = maxOf(anchor.coordinate.accuracyMeters, 95.0)
            ),
            speedMps = cue.estimatedSpeedMps,
            bearingDegrees = cue.headingDegrees ?: anchor.bearingDegrees,
            source = LocationSource.DEAD_RECKONING,
            stepCountDelta = cue.stepCountDelta,
            recordedAtEpochMs = cue.recordedAtEpochMs,
            poorAccuracyFlag = true
        )
        val config = resolveConfig(activeDelivery = true, speedMps = cue.estimatedSpeedMps)
        _telemetry.value = _telemetry.value.copy(
            latestObservation = drObservation,
            deadReckoningFallbackCount = _telemetry.value.deadReckoningFallbackCount + 1
        )
        enqueueAndFlushIfNeeded(deliveryId, drObservation, config, now)
    }

    suspend fun flushNow(deliveryId: String): Result<Unit> {
        val batch = bufferMutex.withLock {
            if (pendingBatch.isEmpty()) {
                return Result.success(Unit)
            }
            val copy = pendingBatch.toList()
            pendingBatch.clear()
            copy
        }
        val result = uploader.uploadBatch(deliveryId, batch)
        if (result.isSuccess) {
            lastBatchFlushMs = clockMs()
            _telemetry.value = _telemetry.value.copy(
                bufferedCount = 0,
                uploadedBatchCount = _telemetry.value.uploadedBatchCount + 1,
                lastUploadError = null
            )
        } else {
            bufferMutex.withLock {
                pendingBatch.addAll(0, batch)
            }
            _telemetry.value = _telemetry.value.copy(
                bufferedCount = batch.size,
                lastUploadError = result.exceptionOrNull()?.message ?: "Upload failed"
            )
        }
        return result
    }

    fun stopTracking() {
        trackingJob?.cancel()
        trackingJob = null
    }

    private fun resolveConfig(activeDelivery: Boolean, speedMps: Double?): SamplingConfig {
        val battery = batteryStatusProvider()
        val movement = samplingPolicy.resolveMovementState(speedMps)
        return samplingPolicy.selectConfig(
            batteryPercent = battery.percent,
            isCharging = battery.isCharging,
            movementState = movement,
            activeDelivery = activeDelivery
        )
    }

    private suspend fun enqueueAndFlushIfNeeded(
        deliveryId: String,
        observation: CollectedObservation,
        config: SamplingConfig,
        nowMs: Long
    ) {
        val shouldFlush = bufferMutex.withLock {
            if (lastBatchFlushMs == 0L) {
                lastBatchFlushMs = nowMs
            }
            pendingBatch.add(observation)
            val buffered = pendingBatch.size
            _telemetry.value = _telemetry.value.copy(bufferedCount = buffered)
            buffered >= config.maxBatchSize || (nowMs - lastBatchFlushMs) >= config.maxBatchAgeMs
        }
        if (shouldFlush) {
            flushNow(deliveryId)
        }
    }
}
