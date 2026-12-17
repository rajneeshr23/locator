package com.locator.delivery.offline

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class SyncBatchSummary(
    val syncedCount: Int = 0,
    val conflictCount: Int = 0,
    val retryNeededCount: Int = 0,
    val failedCount: Int = 0
)

/**
 * Replays queued Room outbox mutations to Locator APIs with idempotency keys,
 * correlation IDs, explicit 409/410/422 conflict handling, and bounded exponential retry tracking.
 */
class OfflineSyncEngine(
    private val syncOutboxDao: SyncOutboxDao,
    private val baseApiUrl: String,
    private val accessTokenProvider: () -> String?,
    private val client: OkHttpClient = OkHttpClient(),
    private val maxRetries: Int = 5,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun processPendingOutbox(): SyncBatchSummary = withContext(ioDispatcher) {
        val pending = syncOutboxDao.listPendingOrRetryable()
        if (pending.isEmpty()) {
            return@withContext SyncBatchSummary()
        }

        val token = accessTokenProvider()?.trim()
        if (token.isNullOrEmpty()) {
            return@withContext SyncBatchSummary(retryNeededCount = pending.size)
        }

        var synced = 0
        var conflicts = 0
        var retriesNeeded = 0
        var failed = 0

        for (item in pending) {
            val now = clockMs()
            syncOutboxDao.updateSyncState(
                id = item.id,
                status = OutboxSyncStatus.SYNCING.name,
                retryCount = item.retryCount,
                httpStatus = item.lastHttpStatus,
                conflictReason = item.conflictReason,
                updatedAt = now
            )

            val url = baseApiUrl.trimEnd('/') + item.endpointPath
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("X-Correlation-Id", item.correlationId)
                .header("X-Idempotency-Key", item.idempotencyKey)

            when (item.httpMethod.uppercase()) {
                "POST" -> reqBuilder.post(item.payloadJson.toRequestBody(jsonMediaType))
                "PATCH" -> reqBuilder.patch(item.payloadJson.toRequestBody(jsonMediaType))
                "PUT" -> reqBuilder.put(item.payloadJson.toRequestBody(jsonMediaType))
                else -> reqBuilder.post(item.payloadJson.toRequestBody(jsonMediaType))
            }

            try {
                client.newCall(reqBuilder.build()).execute().use { response ->
                    val code = response.code
                    val rawBody = response.body?.string().orEmpty()
                    val finishedAt = clockMs()

                    when {
                        response.isSuccessful -> {
                            syncOutboxDao.updateSyncState(
                                id = item.id,
                                status = OutboxSyncStatus.SYNCED.name,
                                retryCount = item.retryCount,
                                httpStatus = code,
                                conflictReason = null,
                                updatedAt = finishedAt
                            )
                            synced++
                        }
                        code == 409 || code == 410 || code == 422 || isTransitionConflict400(code, rawBody) -> {
                            val serverMessage = runCatching { JSONObject(rawBody).optString("message") }
                                .getOrNull()
                                ?.takeIf { it.isNotBlank() }
                                ?: "Server rejected due to conflict or stale state (HTTP $code)"
                            syncOutboxDao.updateSyncState(
                                id = item.id,
                                status = OutboxSyncStatus.CONFLICT_NEEDS_REVIEW.name,
                                retryCount = item.retryCount,
                                httpStatus = code,
                                conflictReason = serverMessage,
                                updatedAt = finishedAt
                            )
                            conflicts++
                        }
                        else -> {
                            val nextRetries = item.retryCount + 1
                            val nextStatus = if (nextRetries >= maxRetries) {
                                failed++
                                OutboxSyncStatus.FAILED
                            } else {
                                retriesNeeded++
                                OutboxSyncStatus.PENDING
                            }
                            syncOutboxDao.updateSyncState(
                                id = item.id,
                                status = nextStatus.name,
                                retryCount = nextRetries,
                                httpStatus = code,
                                conflictReason = if (nextRetries >= maxRetries) "Exhausted retries (HTTP $code)" else null,
                                updatedAt = finishedAt
                            )
                        }
                    }
                }
            } catch (ex: Exception) {
                val nextRetries = item.retryCount + 1
                if (nextRetries >= maxRetries) {
                    failed++
                    syncOutboxDao.updateSyncState(
                        id = item.id,
                        status = OutboxSyncStatus.FAILED.name,
                        retryCount = nextRetries,
                        httpStatus = null,
                        conflictReason = ex.message ?: "Network error",
                        updatedAt = clockMs()
                    )
                } else {
                    retriesNeeded++
                    syncOutboxDao.updateSyncState(
                        id = item.id,
                        status = OutboxSyncStatus.PENDING.name,
                        retryCount = nextRetries,
                        httpStatus = null,
                        conflictReason = null,
                        updatedAt = clockMs()
                    )
                }
            }
        }

        SyncBatchSummary(
            syncedCount = synced,
            conflictCount = conflicts,
            retryNeededCount = retriesNeeded,
            failedCount = failed
        )
    }

    private fun isTransitionConflict400(code: Int, rawBody: String): Boolean {
        if (code != 400 || rawBody.isBlank()) return false
        val errCode = runCatching { JSONObject(rawBody).optString("errorCode") }.getOrNull().orEmpty()
        return errCode.equals("INVALID_STATUS_TRANSITION", ignoreCase = true) ||
            errCode.equals("DELIVERY_ALREADY_COMPLETED", ignoreCase = true)
    }
}
