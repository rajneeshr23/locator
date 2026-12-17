package com.locator.delivery.offline

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.locator.delivery.BuildConfig
import java.util.concurrent.TimeUnit

interface OfflineSyncScheduler {
    fun enqueueOutboxSync()
}

class WorkManagerOfflineScheduler(private val context: Context) : OfflineSyncScheduler {

    override fun enqueueOutboxSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<OfflineOutboxSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_SYNC_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    companion object {
        const val UNIQUE_SYNC_WORK_NAME = "locator_offline_outbox_sync"
    }
}

class OfflineOutboxSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = overrideDatabaseForTests ?: OfflineDatabase.createPersistent(applicationContext)
        val token = overrideTokenProviderForTests?.invoke()
            ?: applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_ACCESS_TOKEN, "")
                .orEmpty()
        val apiBaseUrl = overrideBaseUrlForTests ?: BuildConfig.LOCATOR_API_BASE_URL

        val engine = OfflineSyncEngine(
            syncOutboxDao = db.syncOutboxDao(),
            baseApiUrl = apiBaseUrl,
            accessTokenProvider = { token }
        )

        val summary = engine.processPendingOutbox()
        return if (summary.retryNeededCount > 0) Result.retry() else Result.success()
    }

    companion object {
        const val PREFS_NAME = "locator_offline_auth"
        const val KEY_ACCESS_TOKEN = "access_token"

        fun saveAccessToken(context: Context, token: String?) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ACCESS_TOKEN, token.orEmpty())
                .apply()
        }

        @Volatile
        internal var overrideDatabaseForTests: OfflineDatabase? = null

        @Volatile
        internal var overrideTokenProviderForTests: (() -> String?)? = null

        @Volatile
        internal var overrideBaseUrlForTests: String? = null
    }
}
