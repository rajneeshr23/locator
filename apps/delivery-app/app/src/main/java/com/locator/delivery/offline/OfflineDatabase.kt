package com.locator.delivery.offline

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CachedDeliveryBundleEntity::class,
        CachedReferencePhotoEntity::class,
        SyncOutboxEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class OfflineDatabase : RoomDatabase() {
    abstract fun bundleDao(): OfflineBundleDao
    abstract fun photoDao(): CachedPhotoDao
    abstract fun syncOutboxDao(): SyncOutboxDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE cached_delivery_bundles ADD COLUMN visual_cues_confidence REAL"
                )
            }
        }

        fun createPersistent(context: Context): OfflineDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                OfflineDatabase::class.java,
                "locator_delivery_offline.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build()

        fun createInMemory(context: Context): OfflineDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                OfflineDatabase::class.java
            )
                .allowMainThreadQueries()
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
