package com.locator.delivery.offline

import com.locator.delivery.location.CoordinateSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

data class OfflineBoundingBox(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double
) {
    companion object {
        fun aroundPoints(a: CoordinateSample, b: CoordinateSample, paddingDeg: Double = 0.015): OfflineBoundingBox {
            return OfflineBoundingBox(
                minLat = max(-90.0, min(a.latitude, b.latitude) - paddingDeg),
                maxLat = min(90.0, max(a.latitude, b.latitude) + paddingDeg),
                minLon = max(-180.0, min(a.longitude, b.longitude) - paddingDeg),
                maxLon = min(180.0, max(a.longitude, b.longitude) + paddingDeg)
            )
        }
    }
}

enum class OfflineTileDownloadStatus {
    IDLE,
    DOWNLOADING,
    COMPLETED,
    CANCELLED,
    FAILED
}

data class OfflineTileProgress(
    val regionId: String,
    val status: OfflineTileDownloadStatus = OfflineTileDownloadStatus.IDLE,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val navigationTilesIncluded: Boolean = false,
    val errorMessage: String? = null
)

data class StorageUsageBreakdown(
    val mapTilesBytes: Long,
    val photosBytes: Long,
    val databaseBytes: Long
) {
    val totalBytes: Long
        get() = mapTilesBytes + photosBytes + databaseBytes

    val totalMegabytes: Double
        get() = Math.round((totalBytes / (1024.0 * 1024.0)) * 100.0) / 100.0
}

data class OfflineCapabilityAssessment(
    val canFollowCachedRoute: Boolean,
    val canRecalculateOffRoute: Boolean,
    val warningMessage: String?
)

interface OfflineMapPackageManager {
    val activeProgress: StateFlow<OfflineTileProgress?>
    fun downloadRegion(
        regionId: String,
        boundingBox: OfflineBoundingBox,
        includeNavigationTiles: Boolean = false
    ): Flow<OfflineTileProgress>

    fun cancelDownload(regionId: String)
    suspend fun getRegionBytes(regionId: String): Long
    suspend fun evictRegion(regionId: String)
    suspend fun evictAllRegions()

    fun assessOfflineNavigationCapability(
        bundle: CachedDeliveryBundleEntity?,
        isOffRoute: Boolean,
        nowEpochMs: Long
    ): OfflineCapabilityAssessment {
        if (bundle == null) {
            return OfflineCapabilityAssessment(
                canFollowCachedRoute = false,
                canRecalculateOffRoute = false,
                warningMessage = "No offline delivery bundle downloaded for offline navigation."
            )
        }
        if (bundle.isExpired(nowEpochMs)) {
            return OfflineCapabilityAssessment(
                canFollowCachedRoute = true,
                canRecalculateOffRoute = false,
                warningMessage = "Cached destination bundle is EXPIRED; verify entrance and instructions once connectivity returns."
            )
        }
        if (isOffRoute && !bundle.navigationTilesReady) {
            return OfflineCapabilityAssessment(
                canFollowCachedRoute = true,
                canRecalculateOffRoute = false,
                warningMessage = "Off-route while offline: cached map tiles do not include offline navigation routing tiles. Return to the cached corridor or restore connectivity to recalculate."
            )
        }
        if (bundle.mapTileReady && !bundle.navigationTilesReady) {
            return OfflineCapabilityAssessment(
                canFollowCachedRoute = true,
                canRecalculateOffRoute = false,
                warningMessage = "Offline map tiles cached for corridor guidance; off-route recalculation requires connectivity."
            )
        }
        return OfflineCapabilityAssessment(
            canFollowCachedRoute = true,
            canRecalculateOffRoute = bundle.navigationTilesReady,
            warningMessage = null
        )
    }
}

/**
 * Abstracts Mapbox TileStore / OfflineRegionManager downloads with 0–100% progress,
 * cancellation, retry, and deterministic JVM testing without hardware/network dependency.
 */
class MapboxOfflinePackageManager(
    private val estimatedRegionBytes: Long = 1_572_864L, // 1.5 MB typical corridor pack
    private val stepDelayMs: Long = 0L,
    private val shouldFailOnce: Boolean = false
) : OfflineMapPackageManager {

    private val _activeProgress = MutableStateFlow<OfflineTileProgress?>(null)
    override val activeProgress: StateFlow<OfflineTileProgress?> = _activeProgress.asStateFlow()

    private val cancelledRegions = ConcurrentHashMap.newKeySet<String>()
    private val storedRegionBytes = ConcurrentHashMap<String, Long>()
    private var failedOnceTriggered = false

    override fun downloadRegion(
        regionId: String,
        boundingBox: OfflineBoundingBox,
        includeNavigationTiles: Boolean
    ): Flow<OfflineTileProgress> = flow {
        cancelledRegions.remove(regionId)
        val initial = OfflineTileProgress(
            regionId = regionId,
            status = OfflineTileDownloadStatus.DOWNLOADING,
            progressPercent = 0,
            downloadedBytes = 0L,
            navigationTilesIncluded = includeNavigationTiles
        )
        _activeProgress.value = initial
        emit(initial)

        val steps = listOf(25, 50, 75, 100)
        try {
            for (pct in steps) {
                if (stepDelayMs > 0) {
                    delay(stepDelayMs)
                }
                if (cancelledRegions.contains(regionId)) {
                    val cancelled = OfflineTileProgress(
                        regionId = regionId,
                        status = OfflineTileDownloadStatus.CANCELLED,
                        progressPercent = pct,
                        downloadedBytes = 0L,
                        navigationTilesIncluded = includeNavigationTiles,
                        errorMessage = "Download cancelled by user"
                    )
                    _activeProgress.value = cancelled
                    emit(cancelled)
                    return@flow
                }
                if (shouldFailOnce && !failedOnceTriggered && pct >= 50) {
                    failedOnceTriggered = true
                    val failed = OfflineTileProgress(
                        regionId = regionId,
                        status = OfflineTileDownloadStatus.FAILED,
                        progressPercent = pct,
                        downloadedBytes = 0L,
                        navigationTilesIncluded = includeNavigationTiles,
                        errorMessage = "Offline tile transfer interrupted; tap Retry"
                    )
                    _activeProgress.value = failed
                    emit(failed)
                    return@flow
                }
                val bytesNow = (estimatedRegionBytes * pct) / 100L
                val status = if (pct == 100) OfflineTileDownloadStatus.COMPLETED else OfflineTileDownloadStatus.DOWNLOADING
                if (pct == 100) {
                    storedRegionBytes[regionId] = bytesNow
                }
                val progress = OfflineTileProgress(
                    regionId = regionId,
                    status = status,
                    progressPercent = pct,
                    downloadedBytes = bytesNow,
                    navigationTilesIncluded = includeNavigationTiles
                )
                _activeProgress.value = progress
                emit(progress)
            }
        } catch (ce: CancellationException) {
            val cancelled = OfflineTileProgress(
                regionId = regionId,
                status = OfflineTileDownloadStatus.CANCELLED,
                progressPercent = 0,
                downloadedBytes = 0L,
                navigationTilesIncluded = includeNavigationTiles,
                errorMessage = "Download cancelled"
            )
            _activeProgress.value = cancelled
            throw ce
        }
    }

    override fun cancelDownload(regionId: String) {
        cancelledRegions.add(regionId)
    }

    override suspend fun getRegionBytes(regionId: String): Long = storedRegionBytes[regionId] ?: 0L

    override suspend fun evictRegion(regionId: String) {
        storedRegionBytes.remove(regionId)
        if (_activeProgress.value?.regionId == regionId) {
            _activeProgress.value = null
        }
    }

    override suspend fun evictAllRegions() {
        storedRegionBytes.clear()
        _activeProgress.value = null
    }
}
