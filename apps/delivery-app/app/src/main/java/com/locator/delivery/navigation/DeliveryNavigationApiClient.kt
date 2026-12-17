package com.locator.delivery.navigation

import com.locator.delivery.location.CoordinateSample
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class NavigationApiException(
    val statusCode: Int,
    val errorCode: String,
    override val message: String
) : Exception(message)

interface DeliveryNavigationRepository {
    suspend fun fetchDeliveries(): List<DeliveryAssignment>
    suspend fun fetchDestination(destinationId: String): DestinationDetail
    suspend fun fetchEntrancesAndHandoverPoints(buildingId: String): Pair<List<EntranceOption>, List<HandoverPointOption>>
    suspend fun fetchHandoverRecommendations(
        deliveryId: String,
        riderCoordinate: CoordinateSample?
    ): HandoverRecommendation?
    suspend fun selectHandoverPoint(
        deliveryId: String,
        destinationId: String?,
        handoverPointId: String,
        overrideCustomerPreference: Boolean,
        reason: String?
    )
    suspend fun generateRoute(
        deliveryId: String,
        origin: CoordinateSample,
        destinationCoordinate: CoordinateSample?,
        destinationId: String?,
        targetEntranceId: String?,
        targetHandoverPointId: String?,
        profile: TravelProfile,
        includeAlternatives: Boolean = true
    ): NavigationRoute

    suspend fun recalculateRoute(
        routeId: String,
        currentLocation: CoordinateSample,
        targetEntranceId: String?,
        targetHandoverPointId: String?,
        reason: String
    ): NavigationRoute

    suspend fun updateDeliveryStatus(deliveryId: String, status: String): DeliveryAssignment
    suspend fun completeDelivery(deliveryId: String, handoverNote: String?): DeliveryAssignment
}

class DeliveryNavigationApiClient(
    private val baseApiUrl: String,
    private val accessTokenProvider: () -> String?,
    private val client: OkHttpClient = OkHttpClient(),
    private val correlationIdFactory: () -> String = { UUID.randomUUID().toString() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : DeliveryNavigationRepository {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun fetchDeliveries(): List<DeliveryAssignment> = withContext(ioDispatcher) {
        val body = executeJson("GET", "/deliveries", null)
        val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
        (0 until items.length()).map { idx -> parseDelivery(items.getJSONObject(idx)) }
    }

    override suspend fun fetchDestination(destinationId: String): DestinationDetail = withContext(ioDispatcher) {
        val obj = JSONObject(executeJson("GET", "/destinations/$destinationId", null))
        val coord = obj.getJSONObject("coordinate")
        DestinationDetail(
            id = obj.getString("id"),
            name = obj.getString("name"),
            address = obj.getString("address"),
            buildingId = obj.optNullableString("buildingId"),
            buildingName = obj.optNullableString("buildingName"),
            tower = obj.optNullableString("tower"),
            floor = obj.optNullableString("floor"),
            flatNumber = obj.optNullableString("flatNumber"),
            landmarkNotes = obj.optNullableString("landmarkNotes"),
            coordinate = CoordinateSample(
                coord.getDouble("latitude"),
                coord.getDouble("longitude"),
                coord.optDouble("accuracyMeters", 5.0)
            ),
            preferredEntranceId = obj.optNullableString("preferredEntranceId"),
            preferredHandoverPointId = obj.optNullableString("preferredHandoverPointId"),
            verificationStatus = obj.optString("verificationStatus", "UNVERIFIED")
        )
    }

    override suspend fun fetchEntrancesAndHandoverPoints(
        buildingId: String
    ): Pair<List<EntranceOption>, List<HandoverPointOption>> = withContext(ioDispatcher) {
        val details = JSONObject(executeJson("GET", "/geospatial/buildings/$buildingId/details", null))
        val entrancesArr = details.optJSONArray("entrances") ?: JSONArray()
        val handoversArr = details.optJSONArray("handoverPoints") ?: JSONArray()

        val entrances = (0 until entrancesArr.length()).map { i ->
            val e = entrancesArr.getJSONObject(i)
            val c = e.getJSONObject("coordinate")
            val restrictionsObj = e.optJSONObject("accessRestrictions")
            val isRestricted = e.optBoolean("restricted", false) ||
                (restrictionsObj != null && restrictionsObj.length() > 0 && restrictionsObj.optBoolean("restricted", true))
            EntranceOption(
                id = e.getString("id"),
                buildingId = e.optString("buildingId", buildingId),
                name = e.getString("name"),
                entranceType = e.optString("entranceType", "MAIN_GATE"),
                coordinate = CoordinateSample(c.getDouble("latitude"), c.getDouble("longitude"), c.optDouble("accuracyMeters", 5.0)),
                verificationStatus = e.optString("verificationStatus", "UNVERIFIED"),
                restricted = isRestricted
            )
        }

        val handovers = (0 until handoversArr.length()).map { i ->
            val h = handoversArr.getJSONObject(i)
            val c = h.getJSONObject("coordinate")
            val meta = h.optJSONObject("accessibilityMetadata")
            val isAccessible = if (h.has("accessible") && !h.isNull("accessible")) {
                h.optBoolean("accessible", true)
            } else {
                (meta?.optBoolean("accessible", true) ?: true) &&
                    !(meta?.optBoolean("restricted", false) ?: false) &&
                    !(meta?.optBoolean("closed", false) ?: false) &&
                    !(meta?.optBoolean("unsafe", false) ?: false)
            }
            HandoverPointOption(
                id = h.getString("id"),
                buildingId = h.optString("buildingId", buildingId),
                name = h.getString("name"),
                pointType = h.optString("pointType", "SECURITY_CABIN"),
                coordinate = CoordinateSample(c.getDouble("latitude"), c.getDouble("longitude"), c.optDouble("accuracyMeters", 5.0)),
                verificationStatus = h.optString("verificationStatus", "UNVERIFIED"),
                accessible = isAccessible,
                navigationInstructions = h.optNullableString("navigationInstructions")
            )
        }
        entrances to handovers
    }

    override suspend fun fetchHandoverRecommendations(
        deliveryId: String,
        riderCoordinate: CoordinateSample?
    ): HandoverRecommendation? = withContext(ioDispatcher) {
        val query = if (riderCoordinate != null) {
            "?riderLatitude=${riderCoordinate.latitude}&riderLongitude=${riderCoordinate.longitude}"
        } else {
            ""
        }
        val obj = JSONObject(executeJson("GET", "/handover/recommendations/$deliveryId$query", null))
        val candsArr = obj.optJSONArray("candidates") ?: JSONArray()
        val exclArr = obj.optJSONArray("excludedCandidates") ?: JSONArray()

        val candidates = (0 until candsArr.length()).map { i ->
            val c = candsArr.getJSONObject(i)
            val coordObj = c.optJSONObject("coordinate")
            val restrArr = c.optJSONArray("restrictions") ?: JSONArray()
            RankedHandoverCandidate(
                handoverPointId = c.getString("handoverPointId"),
                name = c.getString("name"),
                pointType = c.getString("pointType"),
                coordinate = coordObj?.let {
                    CoordinateSample(it.getDouble("latitude"), it.getDouble("longitude"), it.optDouble("accuracyMeters", 5.0))
                },
                rank = c.getInt("rank"),
                score = c.getDouble("score"),
                verificationStatus = c.optString("verificationStatus", "UNVERIFIED"),
                accessible = if (c.has("accessible") && !c.isNull("accessible")) c.getBoolean("accessible") else null,
                customerPreferred = c.optBoolean("customerPreferred", false),
                distanceMeters = if (c.has("distanceMeters") && !c.isNull("distanceMeters")) c.getDouble("distanceMeters") else null,
                restrictions = (0 until restrArr.length()).map { idx -> restrArr.getString(idx) },
                navigationInstructions = c.optNullableString("navigationInstructions"),
                explanation = c.optString("explanation", "")
            )
        }

        val excluded = (0 until exclArr.length()).map { i ->
            val e = exclArr.getJSONObject(i)
            val restrArr = e.optJSONArray("restrictions") ?: JSONArray()
            ExcludedHandoverCandidate(
                handoverPointId = e.getString("handoverPointId"),
                name = e.getString("name"),
                pointType = e.getString("pointType"),
                verificationStatus = e.optString("verificationStatus", "UNVERIFIED"),
                customerPreferred = e.optBoolean("customerPreferred", false),
                restrictions = (0 until restrArr.length()).map { idx -> restrArr.getString(idx) },
                exclusionReason = e.optString("exclusionReason", "")
            )
        }

        HandoverRecommendation(
            recommendationId = obj.getString("recommendationId"),
            deliveryId = obj.optNullableString("deliveryId"),
            destinationId = obj.optNullableString("destinationId"),
            recommendedHandoverPointId = obj.getString("recommendedHandoverPointId"),
            customerPreferenceOverridden = obj.optBoolean("customerPreferenceOverridden", false),
            overrideReason = obj.optNullableString("overrideReason"),
            candidates = candidates,
            excludedCandidates = excluded
        )
    }

    override suspend fun selectHandoverPoint(
        deliveryId: String,
        destinationId: String?,
        handoverPointId: String,
        overrideCustomerPreference: Boolean,
        reason: String?
    ): Unit = withContext(ioDispatcher) {
        val payload = JSONObject()
            .put("deliveryId", deliveryId)
            .put("handoverPointId", handoverPointId)
            .put("overrideCustomerPreference", overrideCustomerPreference)
        if (destinationId != null) payload.put("destinationId", destinationId)
        if (!reason.isNullOrBlank()) payload.put("reason", reason)
        executeJson("POST", "/handover/select", payload)
    }

    override suspend fun generateRoute(
        deliveryId: String,
        origin: CoordinateSample,
        destinationCoordinate: CoordinateSample?,
        destinationId: String?,
        targetEntranceId: String?,
        targetHandoverPointId: String?,
        profile: TravelProfile,
        includeAlternatives: Boolean
    ): NavigationRoute = withContext(ioDispatcher) {
        val payload = JSONObject()
            .put("deliveryId", deliveryId)
            .put(
                "origin",
                JSONObject()
                    .put("latitude", origin.latitude)
                    .put("longitude", origin.longitude)
                    .put("accuracyMeters", origin.accuracyMeters)
            )
            .put("profile", profile.name)
            .put("includeAlternatives", includeAlternatives)

        if (destinationCoordinate != null) {
            payload.put(
                "destination",
                JSONObject()
                    .put("latitude", destinationCoordinate.latitude)
                    .put("longitude", destinationCoordinate.longitude)
                    .put("accuracyMeters", destinationCoordinate.accuracyMeters)
            )
        }
        if (destinationId != null) payload.put("destinationId", destinationId)
        if (targetEntranceId != null) payload.put("targetEntranceId", targetEntranceId)
        if (targetHandoverPointId != null) payload.put("targetHandoverPointId", targetHandoverPointId)

        parseRoute(JSONObject(executeJson("POST", "/navigation/routes", payload)))
    }

    override suspend fun recalculateRoute(
        routeId: String,
        currentLocation: CoordinateSample,
        targetEntranceId: String?,
        targetHandoverPointId: String?,
        reason: String
    ): NavigationRoute = withContext(ioDispatcher) {
        val payload = JSONObject()
            .put(
                "currentLocation",
                JSONObject()
                    .put("latitude", currentLocation.latitude)
                    .put("longitude", currentLocation.longitude)
                    .put("accuracyMeters", currentLocation.accuracyMeters)
            )
            .put("reason", reason)
            .put("includeAlternatives", false)
        if (targetEntranceId != null) payload.put("targetEntranceId", targetEntranceId)
        if (targetHandoverPointId != null) payload.put("targetHandoverPointId", targetHandoverPointId)

        parseRoute(JSONObject(executeJson("POST", "/navigation/routes/$routeId/recalculate", payload)))
    }

    override suspend fun updateDeliveryStatus(deliveryId: String, status: String): DeliveryAssignment =
        withContext(ioDispatcher) {
            val payload = JSONObject().put("status", status)
            parseDelivery(JSONObject(executeJson("PATCH", "/deliveries/$deliveryId/status", payload)))
        }

    override suspend fun completeDelivery(deliveryId: String, handoverNote: String?): DeliveryAssignment =
        withContext(ioDispatcher) {
            val payload = JSONObject().put("confirmedManually", true)
            if (!handoverNote.isNullOrBlank()) {
                payload.put("notes", handoverNote)
            }
            parseDelivery(JSONObject(executeJson("POST", "/deliveries/$deliveryId/complete", payload)))
        }

    private fun executeJson(method: String, path: String, body: JSONObject?): String {
        val token = accessTokenProvider()?.trim()
        if (token.isNullOrEmpty()) {
            throw NavigationApiException(401, "UNAUTHORIZED", "Missing delivery partner access token")
        }
        val url = baseApiUrl.trimEnd('/') + path
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("X-Correlation-Id", correlationIdFactory())

        when (method) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post((body?.toString() ?: "{}").toRequestBody(jsonMediaType))
            "PATCH" -> reqBuilder.patch((body?.toString() ?: "{}").toRequestBody(jsonMediaType))
            else -> error("Unsupported HTTP method $method")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errObj = runCatching { JSONObject(raw) }.getOrNull()
                val code = errObj?.optString("errorCode").orEmpty().ifBlank { "HTTP_${response.code}" }
                val msg = errObj?.optString("message").orEmpty().ifBlank { "Request failed (${response.code})" }
                throw NavigationApiException(response.code, code, msg)
            }
            return raw
        }
    }

    private fun parseDelivery(obj: JSONObject): DeliveryAssignment = DeliveryAssignment(
        id = obj.getString("id"),
        destinationId = obj.getString("destinationId"),
        customerId = obj.getString("customerId"),
        deliveryPartnerId = obj.optNullableString("deliveryPartnerId"),
        status = obj.getString("status"),
        selectedEntranceId = obj.optNullableString("selectedEntranceId"),
        selectedHandoverPointId = obj.optNullableString("selectedHandoverPointId"),
        updatedAt = obj.optString(
            "updatedAt",
            obj.optString("completedAt", obj.optString("createdAt", ""))
        )
    )

    private fun parseRoute(obj: JSONObject): NavigationRoute {
        val originObj = obj.getJSONObject("origin")
        val destObj = obj.getJSONObject("destination")
        val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
        val instrArr = obj.optJSONArray("instructions") ?: JSONArray()
        val altsArr = obj.optJSONArray("alternatives") ?: JSONArray()
        val guidanceObj = obj.optJSONObject("lastFiftyMetersGuidance")

        val guidance = guidanceObj?.let {
            val accessArr = it.optJSONArray("accessPathInstructions") ?: JSONArray()
            LastFiftyMetersGuidance(
                buildingName = it.optNullableString("buildingName"),
                tower = it.optNullableString("tower"),
                floor = it.optNullableString("floor"),
                flatNumber = it.optNullableString("flatNumber"),
                entranceName = it.optNullableString("entranceName"),
                entranceVerificationStatus = it.optNullableString("entranceVerificationStatus"),
                handoverPointName = it.optNullableString("handoverPointName"),
                handoverInstructions = it.optNullableString("handoverInstructions"),
                accessPathInstructions = (0 until accessArr.length()).map { i -> accessArr.getString(i) },
                landmarkNotes = it.optNullableString("landmarkNotes")
            )
        }

        return NavigationRoute(
            id = obj.getString("id"),
            deliveryId = obj.getString("deliveryId"),
            destinationId = obj.optNullableString("destinationId"),
            targetEntranceId = obj.optNullableString("targetEntranceId"),
            targetHandoverPointId = obj.optNullableString("targetHandoverPointId"),
            provider = obj.getString("provider"),
            profile = runCatching { TravelProfile.valueOf(obj.getString("profile")) }.getOrDefault(TravelProfile.TWO_WHEELER),
            origin = CoordinateSample(originObj.getDouble("latitude"), originObj.getDouble("longitude"), originObj.optDouble("accuracyMeters", 5.0)),
            destination = CoordinateSample(destObj.getDouble("latitude"), destObj.getDouble("longitude"), destObj.optDouble("accuracyMeters", 5.0)),
            distanceMeters = obj.getDouble("distanceMeters"),
            durationSeconds = obj.getLong("durationSeconds"),
            encodedPolyline = obj.optString("encodedPolyline", ""),
            instructions = (0 until instrArr.length()).map { i -> instrArr.getString(i) },
            steps = parseSteps(stepsArr),
            alternatives = (0 until altsArr.length()).map { i ->
                val a = altsArr.getJSONObject(i)
                RouteAlternative(
                    alternativeIndex = a.getInt("alternativeIndex"),
                    summary = a.getString("summary"),
                    distanceMeters = a.getDouble("distanceMeters"),
                    durationSeconds = a.getLong("durationSeconds"),
                    encodedPolyline = a.optString("encodedPolyline", ""),
                    steps = parseSteps(a.optJSONArray("steps") ?: JSONArray())
                )
            },
            lastFiftyMetersGuidance = guidance,
            recalculatedFromRouteId = obj.optNullableString("recalculatedFromRouteId"),
            recalculationReason = obj.optNullableString("recalculationReason")
        )
    }

    private fun parseSteps(arr: JSONArray): List<ManeuverStep> = (0 until arr.length()).map { i ->
        val s = arr.getJSONObject(i)
        val loc = s.optJSONObject("location")
        ManeuverStep(
            instruction = s.getString("instruction"),
            distanceMeters = s.getDouble("distanceMeters"),
            durationSeconds = s.getLong("durationSeconds"),
            maneuverType = s.optString("maneuverType", "turn"),
            maneuverModifier = s.optNullableString("maneuverModifier"),
            streetName = s.optString("streetName", ""),
            location = loc?.let {
                CoordinateSample(it.getDouble("latitude"), it.getDouble("longitude"), it.optDouble("accuracyMeters", 5.0))
            }
        )
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "").trim()
        return value.ifEmpty { null }
    }
}
