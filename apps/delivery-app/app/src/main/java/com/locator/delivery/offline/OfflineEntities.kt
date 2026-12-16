package com.locator.delivery.offline

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CacheFreshnessStatus {
    FRESH,
    STALE_WARNING,
    EXPIRED
}

enum class OutboxMutationType {
    LOCATION_BATCH,
    INCORRECT_ENTRANCE_REPORT,
    HANDOVER_COMPLETED
}

enum class OutboxSyncStatus {
    PENDING,
    SYNCING,
    SYNCED,
    CONFLICT_NEEDS_REVIEW,
    FAILED
}

@Entity(tableName = "cached_delivery_bundles")
data class CachedDeliveryBundleEntity(
    @PrimaryKey
    @ColumnInfo(name = "delivery_id")
    val deliveryId: String,
    @ColumnInfo(name = "destination_id")
    val destinationId: String,
    @ColumnInfo(name = "destination_name")
    val destinationName: String,
    val address: String,
    @ColumnInfo(name = "building_name")
    val buildingName: String?,
    val tower: String?,
    val floor: String?,
    @ColumnInfo(name = "flat_number")
    val flatNumber: String?,
    @ColumnInfo(name = "landmark_notes")
    val landmarkNotes: String?,
    @ColumnInfo(name = "entrance_id")
    val entranceId: String?,
    @ColumnInfo(name = "entrance_name")
    val entranceName: String?,
    @ColumnInfo(name = "entrance_verification_status")
    val entranceVerificationStatus: String?,
    @ColumnInfo(name = "handover_point_id")
    val handoverPointId: String?,
    @ColumnInfo(name = "handover_point_name")
    val handoverPointName: String?,
    @ColumnInfo(name = "handover_instructions")
    val handoverInstructions: String?,
    @ColumnInfo(name = "handover_verification_status")
    val handoverVerificationStatus: String?,
    @ColumnInfo(name = "target_latitude")
    val targetLatitude: Double,
    @ColumnInfo(name = "target_longitude")
    val targetLongitude: Double,
    @ColumnInfo(name = "route_id")
    val routeId: String,
    @ColumnInfo(name = "route_provider")
    val routeProvider: String,
    @ColumnInfo(name = "route_profile")
    val routeProfile: String,
    @ColumnInfo(name = "route_distance_meters")
    val routeDistanceMeters: Double,
    @ColumnInfo(name = "route_duration_seconds")
    val routeDurationSeconds: Long,
    @ColumnInfo(name = "route_encoded_polyline")
    val routeEncodedPolyline: String,
    @ColumnInfo(name = "route_steps_json")
    val routeStepsJson: String,
    @ColumnInfo(name = "visual_instructions_json")
    val visualInstructionsJson: String,
    @ColumnInfo(name = "translated_templates_json")
    val translatedTemplatesJson: String,
    @ColumnInfo(name = "visual_cues_confidence")
    val visualCuesConfidence: Double?,
    @ColumnInfo(name = "map_tile_region_id")
    val mapTileRegionId: String?,
    @ColumnInfo(name = "map_tile_ready")
    val mapTileReady: Boolean,
    @ColumnInfo(name = "navigation_tiles_ready")
    val navigationTilesReady: Boolean,
    @ColumnInfo(name = "map_tile_bytes")
    val mapTileBytes: Long,
    @ColumnInfo(name = "downloaded_at_epoch_ms")
    val downloadedAtEpochMs: Long,
    @ColumnInfo(name = "expires_at_epoch_ms")
    val expiresAtEpochMs: Long,
    @ColumnInfo(name = "bundle_byte_size")
    val bundleByteSize: Long
) {
    fun isExpired(nowEpochMs: Long): Boolean = nowEpochMs >= expiresAtEpochMs

    fun evaluateFreshness(nowEpochMs: Long): CacheFreshnessStatus {
        if (nowEpochMs >= expiresAtEpochMs) {
            return CacheFreshnessStatus.EXPIRED
        }
        val ttl = (expiresAtEpochMs - downloadedAtEpochMs).coerceAtLeast(1L)
        val remaining = expiresAtEpochMs - nowEpochMs
        return if (remaining <= ttl / 4L) CacheFreshnessStatus.STALE_WARNING else CacheFreshnessStatus.FRESH
    }
}

@Entity(
    tableName = "cached_reference_photos",
    indices = [Index(value = ["delivery_id"])]
)
data class CachedReferencePhotoEntity(
    @PrimaryKey
    @ColumnInfo(name = "media_id")
    val mediaId: String,
    @ColumnInfo(name = "delivery_id")
    val deliveryId: String,
    @ColumnInfo(name = "destination_id")
    val destinationId: String,
    val category: String,
    @ColumnInfo(name = "local_file_path")
    val localFilePath: String,
    @ColumnInfo(name = "sha256_checksum")
    val sha256Checksum: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    val caption: String?,
    @ColumnInfo(name = "byte_size")
    val byteSize: Long,
    @ColumnInfo(name = "downloaded_at_epoch_ms")
    val downloadedAtEpochMs: Long,
    @ColumnInfo(name = "expires_at_epoch_ms")
    val expiresAtEpochMs: Long
) {
    fun isExpired(nowEpochMs: Long): Boolean = nowEpochMs >= expiresAtEpochMs
}

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["idempotency_key"], unique = true),
        Index(value = ["status", "created_at_epoch_ms"])
    ]
)
data class SyncOutboxEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "idempotency_key")
    val idempotencyKey: String,
    @ColumnInfo(name = "correlation_id")
    val correlationId: String,
    @ColumnInfo(name = "delivery_id")
    val deliveryId: String,
    @ColumnInfo(name = "mutation_type")
    val mutationType: String,
    @ColumnInfo(name = "endpoint_path")
    val endpointPath: String,
    @ColumnInfo(name = "http_method")
    val httpMethod: String,
    @ColumnInfo(name = "payload_json")
    val payloadJson: String,
    val status: String,
    @ColumnInfo(name = "retry_count")
    val retryCount: Int,
    @ColumnInfo(name = "last_http_status")
    val lastHttpStatus: Int?,
    @ColumnInfo(name = "conflict_reason")
    val conflictReason: String?,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long
)
