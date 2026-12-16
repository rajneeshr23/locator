package com.locator.delivery.offline

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineBundleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBundle(bundle: CachedDeliveryBundleEntity)

    @Query("SELECT * FROM cached_delivery_bundles WHERE delivery_id = :deliveryId")
    suspend fun getBundle(deliveryId: String): CachedDeliveryBundleEntity?

    @Query("SELECT * FROM cached_delivery_bundles WHERE delivery_id = :deliveryId")
    fun observeBundle(deliveryId: String): Flow<CachedDeliveryBundleEntity?>

    @Query("SELECT * FROM cached_delivery_bundles ORDER BY downloaded_at_epoch_ms DESC")
    suspend fun listAllBundles(): List<CachedDeliveryBundleEntity>

    @Query("SELECT COALESCE(SUM(map_tile_bytes), 0) FROM cached_delivery_bundles WHERE map_tile_ready = 1")
    suspend fun sumMapTileBytes(): Long

    @Query("SELECT COALESCE(SUM(bundle_byte_size), 0) FROM cached_delivery_bundles")
    suspend fun sumBundleMetadataBytes(): Long

    @Query("DELETE FROM cached_delivery_bundles WHERE delivery_id = :deliveryId")
    suspend fun deleteBundle(deliveryId: String)

    @Query("DELETE FROM cached_delivery_bundles WHERE expires_at_epoch_ms <= :nowEpochMs")
    suspend fun deleteExpiredBundles(nowEpochMs: Long): Int

    @Query("DELETE FROM cached_delivery_bundles")
    suspend fun clearAll()
}

@Dao
interface CachedPhotoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhotos(photos: List<CachedReferencePhotoEntity>)

    @Query("SELECT * FROM cached_reference_photos WHERE delivery_id = :deliveryId ORDER BY downloaded_at_epoch_ms DESC")
    suspend fun listPhotosForDelivery(deliveryId: String): List<CachedReferencePhotoEntity>

    @Query("SELECT * FROM cached_reference_photos WHERE media_id = :mediaId")
    suspend fun getPhoto(mediaId: String): CachedReferencePhotoEntity?

    @Query("SELECT COALESCE(SUM(byte_size), 0) FROM cached_reference_photos")
    suspend fun sumPhotoBytes(): Long

    @Query("DELETE FROM cached_reference_photos WHERE delivery_id = :deliveryId")
    suspend fun deletePhotosForDelivery(deliveryId: String)

    @Query("DELETE FROM cached_reference_photos WHERE expires_at_epoch_ms <= :nowEpochMs")
    suspend fun deleteExpiredPhotos(nowEpochMs: Long): Int

    @Query("DELETE FROM cached_reference_photos")
    suspend fun clearAll()
}

@Dao
interface SyncOutboxDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: SyncOutboxEntity): Long

    @Query("SELECT * FROM sync_outbox WHERE idempotency_key = :idempotencyKey LIMIT 1")
    suspend fun findByIdempotencyKey(idempotencyKey: String): SyncOutboxEntity?

    @Query("SELECT * FROM sync_outbox WHERE status IN ('PENDING', 'FAILED') ORDER BY created_at_epoch_ms ASC")
    suspend fun listPendingOrRetryable(): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE delivery_id = :deliveryId ORDER BY created_at_epoch_ms ASC")
    suspend fun listForDelivery(deliveryId: String): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox ORDER BY created_at_epoch_ms ASC")
    fun observeAll(): Flow<List<SyncOutboxEntity>>

    @Query("UPDATE sync_outbox SET status = :status, retry_count = :retryCount, last_http_status = :httpStatus, conflict_reason = :conflictReason, updated_at_epoch_ms = :updatedAt WHERE id = :id")
    suspend fun updateSyncState(
        id: String,
        status: String,
        retryCount: Int,
        httpStatus: Int?,
        conflictReason: String?,
        updatedAt: Long
    )

    @Query("DELETE FROM sync_outbox WHERE status = 'SYNCED' AND updated_at_epoch_ms <= :olderThanEpochMs")
    suspend fun pruneSyncedOlderThan(olderThanEpochMs: Long): Int
}
