package com.locator.delivery.location

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

interface LocationUploader {
    suspend fun uploadBatch(deliveryId: String, observations: List<CollectedObservation>): Result<Unit>
}

/**
 * Serializes filtered/sampled observations and posts them to Location Service `/api/v1/locations/updates`
 * over Kong Gateway with RS256 Bearer JWT and `X-Correlation-Id`.
 */
class LocationBatchUploader(
    private val baseApiUrl: String,
    private val accessTokenProvider: () -> String?,
    private val client: OkHttpClient = OkHttpClient(),
    private val correlationIdFactory: () -> String = { UUID.randomUUID().toString() }
) : LocationUploader {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun uploadBatch(
        deliveryId: String,
        observations: List<CollectedObservation>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (observations.isEmpty()) {
            return@withContext Result.success(Unit)
        }
        val token = accessTokenProvider()?.trim()
        if (token.isNullOrEmpty()) {
            return@withContext Result.failure(IllegalStateException("Missing delivery partner access token"))
        }

        val payloadJson = buildBatchPayloadJson(deliveryId, observations).toString()
        val endpoint = baseApiUrl.trimEnd('/') + "/locations/updates"
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $token")
            .header("X-Correlation-Id", correlationIdFactory())
            .post(payloadJson.toRequestBody(jsonMediaType))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Location upload failed with HTTP ${response.code}")
                }
            }
        }
    }

    internal fun buildBatchPayloadJson(
        deliveryId: String,
        observations: List<CollectedObservation>
    ): JSONObject {
        val array = JSONArray()
        for (obs in observations) {
            val coord = JSONObject()
                .put("latitude", obs.coordinate.latitude)
                .put("longitude", obs.coordinate.longitude)
                .put("accuracyMeters", obs.coordinate.accuracyMeters)

            val item = JSONObject()
                .put("coordinate", coord)
                .put("source", obs.source.name)
                .put("recordedAt", Instant.ofEpochMilli(obs.recordedAtEpochMs).toString())

            if (obs.speedMps != null) {
                item.put("speedMps", obs.speedMps)
            }
            if (obs.bearingDegrees != null) {
                item.put("bearingDegrees", obs.bearingDegrees)
            }
            if (obs.stepCountDelta != null) {
                item.put("stepCountDelta", obs.stepCountDelta)
            }
            array.put(item)
        }
        return JSONObject()
            .put("deliveryId", deliveryId)
            .put("observations", array)
    }
}
