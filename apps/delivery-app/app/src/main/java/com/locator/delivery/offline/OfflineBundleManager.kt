package com.locator.delivery.offline

import com.locator.delivery.location.CollectedObservation
import com.locator.delivery.location.CoordinateSample
import com.locator.delivery.navigation.DestinationDetail
import com.locator.delivery.navigation.EntranceOption
import com.locator.delivery.navigation.HandoverPointOption
import com.locator.delivery.navigation.LastFiftyMetersGuidance
import com.locator.delivery.navigation.ManeuverStep
import com.locator.delivery.navigation.NavigationRoute
import com.locator.delivery.navigation.TravelProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

data class LoadedOfflineBundle(
    val entity: CachedDeliveryBundleEntity,
    val destination: DestinationDetail,
    val route: NavigationRoute,
    val photos: List<CachedReferencePhotoEntity>,
    val visualInstructions: List<String>,
    val translatedTemplates: Map<String, String>,
    val freshnessStatus: CacheFreshnessStatus
)

data class CachedPhotoContent(
    val metadata: CachedReferencePhotoEntity,
    val bytes: ByteArray,
    val checksumVerified: Boolean,
    val isExpired: Boolean
)

class OfflineBundleManager(
    private val database: OfflineDatabase,
    private val mapPackageManager: OfflineMapPackageManager,
    private val photoStorageDir: File,
    private val baseApiUrl: String,
    private val accessTokenProvider: () -> String?,
    private val client: OkHttpClient = OkHttpClient(),
    private val syncScheduler: OfflineSyncScheduler? = null,
    private val defaultTtlMs: Long = 12 * 60 * 60 * 1000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun downloadDeliveryBundle(
        deliveryId: String,
        destination: DestinationDetail,
        selectedEntrance: EntranceOption?,
        selectedHandover: HandoverPointOption?,
        route: NavigationRoute,
        preferredLanguage: String = "hi",
        includeNavigationTiles: Boolean = false
    ): LoadedOfflineBundle = withContext(ioDispatcher) {
        if (!photoStorageDir.exists()) {
            photoStorageDir.mkdirs()
        }

        val (visualInstructions, visualConfidence) = fetchVisionCuesBestEffort(destination.id)
        val translatedTemplates = buildOrFetchTranslatedTemplates(
            preferredLanguage = preferredLanguage,
            entranceName = selectedEntrance?.name ?: route.lastFiftyMetersGuidance?.entranceName,
            handoverName = selectedHandover?.name ?: route.lastFiftyMetersGuidance?.handoverPointName,
            handoverInstruction = selectedHandover?.navigationInstructions
                ?: route.lastFiftyMetersGuidance?.handoverInstructions
        )
        val cachedPhotos = downloadReferencePhotosBestEffort(
            deliveryId = deliveryId,
            destinationId = destination.id
        )

        val regionId = "delivery-$deliveryId"
        val bbox = OfflineBoundingBox.aroundPoints(route.origin, route.destination)
        val tileFinal = mapPackageManager
            .downloadRegion(regionId, bbox, includeNavigationTiles)
            .last()

        val stepsArray = JSONArray()
        for (step in route.steps) {
            val sObj = JSONObject()
                .put("instruction", step.instruction)
                .put("distanceMeters", step.distanceMeters)
                .put("durationSeconds", step.durationSeconds)
                .put("maneuverType", step.maneuverType)
                .put("streetName", step.streetName)
            step.maneuverModifier?.let { sObj.put("maneuverModifier", it) }
            step.location?.let { loc ->
                sObj.put(
                    "location",
                    JSONObject()
                        .put("latitude", loc.latitude)
                        .put("longitude", loc.longitude)
                        .put("accuracyMeters", loc.accuracyMeters)
                )
            }
            stepsArray.put(sObj)
        }

        val visualArr = JSONArray(visualInstructions)
        val templatesObj = JSONObject()
        translatedTemplates.forEach { (k, v) -> templatesObj.put(k, v) }

        val stepsJson = stepsArray.toString()
        val visualJson = visualArr.toString()
        val templatesJson = templatesObj.toString()
        val now = clockMs()
        val metadataBytes = (stepsJson.length + visualJson.length + templatesJson.length + route.encodedPolyline.length + 1024).toLong()

        val bundleEntity = CachedDeliveryBundleEntity(
            deliveryId = deliveryId,
            destinationId = destination.id,
            destinationName = destination.name,
            address = destination.address,
            buildingName = destination.buildingName,
            tower = destination.tower,
            floor = destination.floor,
            flatNumber = destination.flatNumber,
            landmarkNotes = destination.landmarkNotes,
            entranceId = selectedEntrance?.id ?: route.targetEntranceId,
            entranceName = selectedEntrance?.name ?: route.lastFiftyMetersGuidance?.entranceName,
            entranceVerificationStatus = selectedEntrance?.verificationStatus
                ?: route.lastFiftyMetersGuidance?.entranceVerificationStatus,
            handoverPointId = selectedHandover?.id ?: route.targetHandoverPointId,
            handoverPointName = selectedHandover?.name ?: route.lastFiftyMetersGuidance?.handoverPointName,
            handoverInstructions = selectedHandover?.navigationInstructions
                ?: route.lastFiftyMetersGuidance?.handoverInstructions,
            handoverVerificationStatus = selectedHandover?.verificationStatus,
            targetLatitude = route.destination.latitude,
            targetLongitude = route.destination.longitude,
            routeId = route.id,
            routeProvider = route.provider,
            routeProfile = route.profile.name,
            routeDistanceMeters = route.distanceMeters,
            routeDurationSeconds = route.durationSeconds,
            routeEncodedPolyline = route.encodedPolyline,
            routeStepsJson = stepsJson,
            visualInstructionsJson = visualJson,
            translatedTemplatesJson = templatesJson,
            visualCuesConfidence = visualConfidence,
            mapTileRegionId = regionId,
            mapTileReady = tileFinal.status == OfflineTileDownloadStatus.COMPLETED,
            navigationTilesReady = tileFinal.navigationTilesIncluded && tileFinal.status == OfflineTileDownloadStatus.COMPLETED,
            mapTileBytes = tileFinal.downloadedBytes,
            downloadedAtEpochMs = now,
            expiresAtEpochMs = now + defaultTtlMs,
            bundleByteSize = metadataBytes
        )

        database.bundleDao().upsertBundle(bundleEntity)
        if (cachedPhotos.isNotEmpty()) {
            database.photoDao().upsertPhotos(cachedPhotos)
        }

        toLoadedBundle(bundleEntity, cachedPhotos)
    }

    suspend fun loadCachedBundle(deliveryId: String): LoadedOfflineBundle? = withContext(ioDispatcher) {
        val entity = database.bundleDao().getBundle(deliveryId) ?: return@withContext null
        val photos = database.photoDao().listPhotosForDelivery(deliveryId)
        toLoadedBundle(entity, photos)
    }

    suspend fun openCachedPhoto(mediaId: String): CachedPhotoContent? = withContext(ioDispatcher) {
        val meta = database.photoDao().getPhoto(mediaId) ?: return@withContext null
        val file = File(meta.localFilePath)
        if (!file.exists()) {
            return@withContext null
        }
        val bytes = file.readBytes()
        val actualSha = sha256Hex(bytes)
        CachedPhotoContent(
            metadata = meta,
            bytes = bytes,
            checksumVerified = actualSha.equals(meta.sha256Checksum, ignoreCase = true),
            isExpired = meta.isExpired(clockMs())
        )
    }

    suspend fun queueIncorrectEntranceReport(
        deliveryId: String,
        buildingId: String?,
        entranceId: String?,
        reportType: String,
        description: String,
        actionSuffix: String = "default"
    ): SyncOutboxEntity = withContext(ioDispatcher) {
        val now = clockMs()
        val idempotencyKey = deterministicUuid("report:$deliveryId:$entranceId:$reportType:$actionSuffix")
        val payload = JSONObject()
            .put("deliveryId", deliveryId)
            .put("reportType", reportType)
            .put("description", description)
        buildingId?.let { payload.put("buildingId", it) }
        entranceId?.let { payload.put("entranceId", it) }

        val entry = SyncOutboxEntity(
            id = UUID.randomUUID().toString(),
            idempotencyKey = idempotencyKey,
            correlationId = UUID.randomUUID().toString(),
            deliveryId = deliveryId,
            mutationType = OutboxMutationType.INCORRECT_ENTRANCE_REPORT.name,
            endpointPath = "/feedback/location-report",
            httpMethod = "POST",
            payloadJson = payload.toString(),
            status = OutboxSyncStatus.PENDING.name,
            retryCount = 0,
            lastHttpStatus = null,
            conflictReason = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        enqueueUnique(entry)
    }

    suspend fun queueHandoverCompleted(
        deliveryId: String,
        handoverPointId: String?,
        notes: String?
    ): SyncOutboxEntity = withContext(ioDispatcher) {
        val now = clockMs()
        val idempotencyKey = deterministicUuid("complete:$deliveryId")
        val payload = JSONObject().put("confirmedManually", true)
        handoverPointId?.let { payload.put("handoverPointId", it) }
        notes?.takeIf { it.isNotBlank() }?.let { payload.put("notes", it) }

        val entry = SyncOutboxEntity(
            id = UUID.randomUUID().toString(),
            idempotencyKey = idempotencyKey,
            correlationId = UUID.randomUUID().toString(),
            deliveryId = deliveryId,
            mutationType = OutboxMutationType.HANDOVER_COMPLETED.name,
            endpointPath = "/deliveries/$deliveryId/complete",
            httpMethod = "POST",
            payloadJson = payload.toString(),
            status = OutboxSyncStatus.PENDING.name,
            retryCount = 0,
            lastHttpStatus = null,
            conflictReason = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        enqueueUnique(entry)
    }

    suspend fun queueLocationBatch(
        deliveryId: String,
        observations: List<CollectedObservation>,
        batchKey: String
    ): SyncOutboxEntity? = withContext(ioDispatcher) {
        if (observations.isEmpty()) return@withContext null
        val now = clockMs()
        val idempotencyKey = deterministicUuid("loc:$deliveryId:$batchKey")
        val array = JSONArray()
        for (obs in observations) {
            val item = JSONObject()
                .put(
                    "coordinate",
                    JSONObject()
                        .put("latitude", obs.coordinate.latitude)
                        .put("longitude", obs.coordinate.longitude)
                        .put("accuracyMeters", obs.coordinate.accuracyMeters)
                )
                .put("source", obs.source.name)
                .put("recordedAt", Instant.ofEpochMilli(obs.recordedAtEpochMs).toString())
            obs.speedMps?.let { item.put("speedMps", it) }
            obs.bearingDegrees?.let { item.put("bearingDegrees", it) }
            obs.stepCountDelta?.let { item.put("stepCountDelta", it) }
            array.put(item)
        }
        val payload = JSONObject()
            .put("deliveryId", deliveryId)
            .put("observations", array)

        val entry = SyncOutboxEntity(
            id = UUID.randomUUID().toString(),
            idempotencyKey = idempotencyKey,
            correlationId = UUID.randomUUID().toString(),
            deliveryId = deliveryId,
            mutationType = OutboxMutationType.LOCATION_BATCH.name,
            endpointPath = "/locations/updates",
            httpMethod = "POST",
            payloadJson = payload.toString(),
            status = OutboxSyncStatus.PENDING.name,
            retryCount = 0,
            lastHttpStatus = null,
            conflictReason = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        enqueueUnique(entry)
    }

    fun observeOutbox(): Flow<List<SyncOutboxEntity>> = database.syncOutboxDao().observeAll()

    suspend fun getStorageUsageBreakdown(): StorageUsageBreakdown = withContext(ioDispatcher) {
        val tileBytes = database.bundleDao().sumMapTileBytes()
        val photoBytes = database.photoDao().sumPhotoBytes()
        val dbBytes = database.bundleDao().sumBundleMetadataBytes()
        StorageUsageBreakdown(
            mapTilesBytes = tileBytes,
            photosBytes = photoBytes,
            databaseBytes = dbBytes
        )
    }

    suspend fun evictDeliveryCache(deliveryId: String) = withContext(ioDispatcher) {
        val bundle = database.bundleDao().getBundle(deliveryId)
        bundle?.mapTileRegionId?.let { mapPackageManager.evictRegion(it) }
        val photos = database.photoDao().listPhotosForDelivery(deliveryId)
        photos.forEach { runCatching { File(it.localFilePath).delete() } }
        database.photoDao().deletePhotosForDelivery(deliveryId)
        database.bundleDao().deleteBundle(deliveryId)
    }

    suspend fun evictAllCache() = withContext(ioDispatcher) {
        mapPackageManager.evictAllRegions()
        photoStorageDir.listFiles()?.forEach { runCatching { it.delete() } }
        database.photoDao().clearAll()
        database.bundleDao().clearAll()
    }

    suspend fun purgeExpiredCache(): Int = withContext(ioDispatcher) {
        val now = clockMs()
        val photosRemoved = database.photoDao().deleteExpiredPhotos(now)
        val bundlesRemoved = database.bundleDao().deleteExpiredBundles(now)
        photosRemoved + bundlesRemoved
    }

    private suspend fun enqueueUnique(entry: SyncOutboxEntity): SyncOutboxEntity {
        val insertedRowId = database.syncOutboxDao().insertIgnore(entry)
        if (insertedRowId == -1L) {
            return database.syncOutboxDao().findByIdempotencyKey(entry.idempotencyKey) ?: entry
        }
        syncScheduler?.enqueueOutboxSync()
        return entry
    }

    private fun fetchVisionCuesBestEffort(destinationId: String): Pair<List<String>, Double?> {
        val token = accessTokenProvider()?.trim()
        if (token.isNullOrEmpty() || baseApiUrl.isBlank()) {
            return listOf("Verify entrance signboard and landmark cues before handover.") to null
        }
        val req = Request.Builder()
            .url(baseApiUrl.trimEnd('/') + "/vision/analyses/by-destination/$destinationId")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@use emptyList<String>() to null
                }
                val arr = JSONArray(resp.body?.string().orEmpty())
                val cues = mutableListOf<String>()
                var maxConf: Double? = null
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    obj.optString("suggestedInstruction").takeIf { it.isNotBlank() }?.let { cues.add(it) }
                    obj.optString("description").takeIf { it.isNotBlank() && it !in cues }?.let { cues.add(it) }
                    if (obj.has("confidence") && !obj.isNull("confidence")) {
                        val c = obj.getDouble("confidence")
                        maxConf = if (maxConf == null) c else maxOf(maxConf!!, c)
                    }
                }
                if (cues.isEmpty()) {
                    listOf("Visual cues cached; verify visible entrance signboards.") to maxConf
                } else {
                    cues to maxConf
                }
            }
        }.getOrElse {
            listOf("Verify entrance signboard and landmark cues before handover.") to null
        }
    }

    private fun downloadReferencePhotosBestEffort(
        deliveryId: String,
        destinationId: String
    ): List<CachedReferencePhotoEntity> {
        val token = accessTokenProvider()?.trim()
        if (token.isNullOrEmpty() || baseApiUrl.isBlank()) {
            return emptyList()
        }
        val req = Request.Builder()
            .url(baseApiUrl.trimEnd('/') + "/media/by-destination/$destinationId")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                val result = mutableListOf<CachedReferencePhotoEntity>()
                val now = clockMs()
                for (i in 0 until minOf(arr.length(), 4)) {
                    val item = arr.getJSONObject(i)
                    val mediaId = item.getString("id")
                    val downloadUrl = item.optString("downloadUrl", "").ifBlank {
                        item.optString("thumbnailUrl", "")
                    }
                    if (downloadUrl.isBlank()) continue
                    val contentType = item.optString("contentType", "image/jpeg")
                    val bytes = downloadBytes(downloadUrl) ?: continue
                    val ext = if (contentType.contains("png")) "png" else if (contentType.contains("webp")) "webp" else "jpg"
                    val targetFile = File(photoStorageDir, "$mediaId.$ext")
                    targetFile.writeBytes(bytes)
                    val checksum = sha256Hex(bytes)
                    result.add(
                        CachedReferencePhotoEntity(
                            mediaId = mediaId,
                            deliveryId = deliveryId,
                            destinationId = destinationId,
                            category = item.optString("category", "ENTRANCE"),
                            localFilePath = targetFile.absolutePath,
                            sha256Checksum = checksum,
                            mimeType = contentType,
                            caption = item.optString("description", "").ifBlank { null },
                            byteSize = bytes.size.toLong(),
                            downloadedAtEpochMs = now,
                            expiresAtEpochMs = now + defaultTtlMs
                        )
                    )
                }
                result
            }
        }.getOrElse { emptyList() }
    }

    private fun downloadBytes(url: String): ByteArray? {
        val req = Request.Builder().url(url).get().build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.bytes()
            }
        }.getOrNull()
    }

    private fun buildOrFetchTranslatedTemplates(
        preferredLanguage: String,
        entranceName: String?,
        handoverName: String?,
        handoverInstruction: String?
    ): Map<String, String> {
        val englishArrived = "I have arrived at ${entranceName ?: "your gate"} for handover at ${handoverName ?: "the drop point"}."
        val templates = linkedMapOf(
            "arrived_en" to englishArrived,
            "instructions_en" to (handoverInstruction ?: "Please confirm handover at the designated entrance.")
        )

        val token = accessTokenProvider()?.trim()
        if (!token.isNullOrEmpty() && baseApiUrl.isNotBlank() && preferredLanguage.lowercase() != "en") {
            val translated = translateTextBestEffort(englishArrived, preferredLanguage, token)
            if (translated != null) {
                templates["arrived_$preferredLanguage"] = translated
                return templates
            }
        }

        // Deterministic offline phrase templates if translation service is unavailable
        if (preferredLanguage.equals("hi", ignoreCase = true)) {
            templates["arrived_hi"] = "मैं ${entranceName ?: "मुख्य गेट"} पर पहुँच गया हूँ (${handoverName ?: "हैंडओवर पॉइंट"})."
        }
        return templates
    }

    private fun translateTextBestEffort(text: String, targetLang: String, token: String): String? {
        val body = JSONObject()
            .put("text", text)
            .put("sourceLanguage", "en")
            .put("targetLanguage", targetLang)
            .toString()
            .toRequestBody(jsonMediaType)
        val req = Request.Builder()
            .url(baseApiUrl.trimEnd('/') + "/translations/text")
            .header("Authorization", "Bearer $token")
            .post(body)
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                json.optString("translatedText", "").ifBlank { null }
            }
        }.getOrNull()
    }

    private fun toLoadedBundle(
        entity: CachedDeliveryBundleEntity,
        photos: List<CachedReferencePhotoEntity>
    ): LoadedOfflineBundle {
        val stepsArr = JSONArray(entity.routeStepsJson)
        val steps = (0 until stepsArr.length()).map { i ->
            val s = stepsArr.getJSONObject(i)
            val loc = s.optJSONObject("location")
            ManeuverStep(
                instruction = s.getString("instruction"),
                distanceMeters = s.getDouble("distanceMeters"),
                durationSeconds = s.getLong("durationSeconds"),
                maneuverType = s.optString("maneuverType", "turn"),
                maneuverModifier = s.optString("maneuverModifier", "").ifBlank { null },
                streetName = s.optString("streetName", ""),
                location = loc?.let {
                    CoordinateSample(it.getDouble("latitude"), it.getDouble("longitude"), it.optDouble("accuracyMeters", 5.0))
                }
            )
        }
        val visualArr = JSONArray(entity.visualInstructionsJson)
        val visualList = (0 until visualArr.length()).map { i -> visualArr.getString(i) }

        val tmplObj = JSONObject(entity.translatedTemplatesJson)
        val tmplMap = linkedMapOf<String, String>()
        for (key in tmplObj.keys()) {
            tmplMap[key] = tmplObj.getString(key)
        }

        val dest = DestinationDetail(
            id = entity.destinationId,
            name = entity.destinationName,
            address = entity.address,
            buildingName = entity.buildingName,
            tower = entity.tower,
            floor = entity.floor,
            flatNumber = entity.flatNumber,
            landmarkNotes = entity.landmarkNotes,
            coordinate = CoordinateSample(entity.targetLatitude, entity.targetLongitude, 5.0),
            preferredEntranceId = entity.entranceId,
            preferredHandoverPointId = entity.handoverPointId
        )

        val route = NavigationRoute(
            id = entity.routeId,
            deliveryId = entity.deliveryId,
            destinationId = entity.destinationId,
            targetEntranceId = entity.entranceId,
            targetHandoverPointId = entity.handoverPointId,
            provider = "${entity.routeProvider} (offline-cached)",
            profile = runCatching { TravelProfile.valueOf(entity.routeProfile) }.getOrDefault(TravelProfile.TWO_WHEELER),
            origin = steps.firstOrNull()?.location ?: CoordinateSample(entity.targetLatitude, entity.targetLongitude, 8.0),
            destination = CoordinateSample(entity.targetLatitude, entity.targetLongitude, 5.0),
            distanceMeters = entity.routeDistanceMeters,
            durationSeconds = entity.routeDurationSeconds,
            encodedPolyline = entity.routeEncodedPolyline,
            instructions = visualList,
            steps = steps,
            alternatives = emptyList(),
            lastFiftyMetersGuidance = LastFiftyMetersGuidance(
                buildingName = entity.buildingName,
                tower = entity.tower,
                floor = entity.floor,
                flatNumber = entity.flatNumber,
                entranceName = entity.entranceName,
                entranceVerificationStatus = entity.entranceVerificationStatus,
                handoverPointName = entity.handoverPointName,
                handoverInstructions = entity.handoverInstructions,
                accessPathInstructions = visualList,
                landmarkNotes = entity.landmarkNotes
            )
        )

        return LoadedOfflineBundle(
            entity = entity,
            destination = dest,
            route = route,
            photos = photos,
            visualInstructions = visualList,
            translatedTemplates = tmplMap,
            freshnessStatus = entity.evaluateFreshness(clockMs())
        )
    }

    private fun deterministicUuid(seed: String): String =
        UUID.nameUUIDFromBytes(seed.toByteArray(Charsets.UTF_8)).toString()

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
