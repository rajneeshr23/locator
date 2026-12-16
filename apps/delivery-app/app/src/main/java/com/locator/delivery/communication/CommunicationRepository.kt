package com.locator.delivery.communication

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

interface CommunicationRepository {
    suspend fun getOrCreateConversation(
        deliveryId: String,
        customerId: String,
        deliveryPartnerId: String,
        customerLanguage: String,
        partnerLanguage: String
    ): ConversationSummary

    suspend fun listMessages(conversationId: String): List<ChatMessageItem>

    suspend fun sendMessage(
        conversationId: String,
        originalText: String,
        sourceLanguage: String,
        targetLanguage: String,
        preserveEntities: List<String> = emptyList(),
        templateKey: String? = null,
        clientMessageId: String? = null
    ): ChatMessageItem

    suspend fun updateMessageStatus(messageId: String, status: String): ChatMessageItem

    suspend fun fetchTemplates(
        language: String,
        landmark: String? = null,
        entranceName: String? = null,
        gateNumber: String? = null,
        flatNumber: String? = null
    ): List<DeliveryTemplateOption>

    suspend fun speechTranslateInMemory(
        audioBytes: ByteArray,
        targetLanguage: String,
        sourceLanguage: String? = null,
        preserveEntities: List<String> = emptyList()
    ): SpeechTranslateResult

    fun connectWebSocket(
        conversationId: String,
        onMessage: (ChatMessageItem) -> Unit,
        onStatus: (ChatMessageStatusUpdate) -> Unit,
        onConnectionChange: (WebSocketConnectionStatus) -> Unit
    ): Closeable
}

class CommunicationApiClient(
    private val baseApiUrl: String,
    private val accessTokenProvider: () -> String?,
    private val client: OkHttpClient = OkHttpClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : CommunicationRepository {

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val audioMedia = "audio/wav".toMediaType()

    override suspend fun getOrCreateConversation(
        deliveryId: String,
        customerId: String,
        deliveryPartnerId: String,
        customerLanguage: String,
        partnerLanguage: String
    ): ConversationSummary = withContext(ioDispatcher) {
        val getReq = authenticatedRequest("/communications/conversations/by-delivery/$deliveryId").get().build()
        client.newCall(getReq).execute().use { resp ->
            if (resp.isSuccessful) {
                return@withContext parseConversation(JSONObject(resp.body?.string().orEmpty()))
            }
        }
        val payload = JSONObject()
            .put("deliveryId", deliveryId)
            .put("customerId", customerId)
            .put("deliveryPartnerId", deliveryPartnerId)
            .put("customerLanguage", customerLanguage)
            .put("partnerLanguage", partnerLanguage)
            .toString()
        val postReq = authenticatedRequest("/communications/conversations")
            .post(payload.toRequestBody(jsonMedia))
            .build()
        client.newCall(postReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Conversation setup failed HTTP ${resp.code}: $raw")
            }
            parseConversation(JSONObject(raw))
        }
    }

    override suspend fun listMessages(conversationId: String): List<ChatMessageItem> = withContext(ioDispatcher) {
        val req = authenticatedRequest("/communications/conversations/$conversationId/messages?page=0&size=50")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Failed to load messages HTTP ${resp.code}: $raw")
            }
            val arr = JSONObject(raw).optJSONArray("items") ?: JSONArray()
            (0 until arr.length()).map { idx -> parseMessage(arr.getJSONObject(idx)) }
        }
    }

    override suspend fun sendMessage(
        conversationId: String,
        originalText: String,
        sourceLanguage: String,
        targetLanguage: String,
        preserveEntities: List<String>,
        templateKey: String?,
        clientMessageId: String?
    ): ChatMessageItem = withContext(ioDispatcher) {
        val body = JSONObject()
            .put("originalText", originalText)
            .put("sourceLanguage", sourceLanguage)
            .put("targetLanguage", targetLanguage)
            .put("preserveEntities", JSONArray(preserveEntities))
        templateKey?.let { body.put("templateKey", it) }
        clientMessageId?.let { body.put("clientMessageId", it) }

        val req = authenticatedRequest("/communications/conversations/$conversationId/messages")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Send message failed HTTP ${resp.code}: $raw")
            }
            parseMessage(JSONObject(raw))
        }
    }

    override suspend fun updateMessageStatus(messageId: String, status: String): ChatMessageItem = withContext(ioDispatcher) {
        val body = JSONObject().put("status", status).toString()
        val req = authenticatedRequest("/communications/messages/$messageId/status")
            .post(body.toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Status update failed HTTP ${resp.code}: $raw")
            }
            parseMessage(JSONObject(raw))
        }
    }

    override suspend fun fetchTemplates(
        language: String,
        landmark: String?,
        entranceName: String?,
        gateNumber: String?,
        flatNumber: String?
    ): List<DeliveryTemplateOption> = withContext(ioDispatcher) {
        val params = mutableListOf("language=${urlEncode(language)}")
        landmark?.takeIf { it.isNotBlank() }?.let { params.add("landmark=${urlEncode(it)}") }
        entranceName?.takeIf { it.isNotBlank() }?.let { params.add("entrance_name=${urlEncode(it)}") }
        gateNumber?.takeIf { it.isNotBlank() }?.let { params.add("gate_number=${urlEncode(it)}") }
        flatNumber?.takeIf { it.isNotBlank() }?.let { params.add("flat_number=${urlEncode(it)}") }

        val req = authenticatedRequest("/translations/templates?${params.joinToString("&")}")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Fetch templates failed HTTP ${resp.code}: $raw")
            }
            val arr = JSONObject(raw).optJSONArray("templates") ?: JSONArray()
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                DeliveryTemplateOption(
                    key = o.getString("key"),
                    category = o.getString("category"),
                    language = o.getString("language"),
                    template = o.getString("template"),
                    renderedText = o.optString("renderedText", "").ifBlank { null }
                )
            }
        }
    }

    override suspend fun speechTranslateInMemory(
        audioBytes: ByteArray,
        targetLanguage: String,
        sourceLanguage: String?,
        preserveEntities: List<String>
    ): SpeechTranslateResult = withContext(ioDispatcher) {
        // Strictly in-memory multipart upload: zero disk persistence of audio bytes
        val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("audio", "voice.wav", audioBytes.toRequestBody(audioMedia))
            .addFormDataPart("targetLanguage", targetLanguage)
        sourceLanguage?.takeIf { it.isNotBlank() }?.let {
            multipartBuilder.addFormDataPart("sourceLanguage", it)
        }
        preserveEntities.forEach { entity ->
            multipartBuilder.addFormDataPart("preserveEntities", entity)
        }

        val req = authenticatedRequest("/translations/speech-translate")
            .post(multipartBuilder.build())
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@use SpeechTranslateResult(
                        originalText = null,
                        translatedText = null,
                        detectedSourceLanguage = sourceLanguage,
                        targetLanguage = targetLanguage,
                        provider = "unavailable",
                        textFallbackRequired = true,
                        fallbackReason = "Voice translation returned HTTP ${resp.code}; switched to text fallback."
                    )
                }
                val json = JSONObject(raw)
                val entArr = json.optJSONArray("preservedEntities") ?: JSONArray()
                val entities = (0 until entArr.length()).map { entArr.getString(it) }
                SpeechTranslateResult(
                    originalText = json.optString("originalText", "").ifBlank { null },
                    translatedText = json.optString("translatedText", "").ifBlank { null },
                    detectedSourceLanguage = json.optString("detectedSourceLanguage", "").ifBlank { null },
                    targetLanguage = json.optString("targetLanguage", targetLanguage),
                    provider = json.optString("provider", "unknown"),
                    preservedEntities = entities,
                    textFallbackRequired = json.optBoolean("textFallbackRequired", false),
                    fallbackReason = json.optString("fallbackReason", "").ifBlank { null }
                )
            }
        }.getOrElse { err ->
            SpeechTranslateResult(
                originalText = null,
                translatedText = null,
                detectedSourceLanguage = sourceLanguage,
                targetLanguage = targetLanguage,
                provider = "unavailable",
                textFallbackRequired = true,
                fallbackReason = err.message ?: "Voice translation unavailable; use text input instead."
            )
        }
    }

    override fun connectWebSocket(
        conversationId: String,
        onMessage: (ChatMessageItem) -> Unit,
        onStatus: (ChatMessageStatusUpdate) -> Unit,
        onConnectionChange: (WebSocketConnectionStatus) -> Unit
    ): Closeable {
        val token = accessTokenProvider()?.trim().orEmpty()
        if (token.isEmpty()) {
            onConnectionChange(WebSocketConnectionStatus.DISCONNECTED)
            return Closeable { }
        }
        val base = baseApiUrl.trimEnd('/').removeSuffix("/api/v1")
        val wsUrl = base.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") +
            "/ws/communications?token=${urlEncode(token)}"

        onConnectionChange(WebSocketConnectionStatus.CONNECTING)
        val req = Request.Builder()
            .url(wsUrl)
            .header("Authorization", "Bearer $token")
            .build()

        var stompConnected = false
        val ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("CONNECT\naccept-version:1.2\nAuthorization:Bearer $token\nhost:locator\n\n\u0000")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                text.split('\u0000').filter { it.isNotBlank() }.forEach { chunk ->
                    val lines = chunk.split("\r\n", "\n")
                    val command = lines.firstOrNull()?.trim().orEmpty()
                    if (command == "CONNECTED") {
                        stompConnected = true
                        onConnectionChange(WebSocketConnectionStatus.CONNECTED)
                        webSocket.send("SUBSCRIBE\nid:msg\ndestination:/topic/conversations/$conversationId\n\n\u0000")
                        webSocket.send("SUBSCRIBE\nid:status\ndestination:/topic/conversations/$conversationId/status\n\n\u0000")
                    } else if (command == "MESSAGE") {
                        val splitIdx = chunk.indexOf("\n\n")
                        val headerPart = if (splitIdx >= 0) chunk.substring(0, splitIdx) else chunk
                        val bodyPart = if (splitIdx >= 0) chunk.substring(splitIdx + 2).trim() else ""
                        if (bodyPart.isNotEmpty()) {
                            runCatching {
                                val json = JSONObject(bodyPart)
                                if (headerPart.contains("/status")) {
                                    onStatus(
                                        ChatMessageStatusUpdate(
                                            messageId = json.getString("messageId"),
                                            conversationId = json.getString("conversationId"),
                                            deliveryStatus = json.getString("deliveryStatus")
                                        )
                                    )
                                } else {
                                    onMessage(parseMessage(json))
                                }
                            }
                        }
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                stompConnected = false
                onConnectionChange(WebSocketConnectionStatus.DISCONNECTED)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                stompConnected = false
                onConnectionChange(WebSocketConnectionStatus.DISCONNECTED)
            }
        })

        return Closeable {
            runCatching {
                if (stompConnected) {
                    ws.send("DISCONNECT\n\n\u0000")
                }
                ws.close(1000, "Chat closed")
            }
        }
    }

    private fun authenticatedRequest(path: String): Request.Builder {
        val builder = Request.Builder()
            .url(baseApiUrl.trimEnd('/') + path)
            .header("X-Correlation-Id", UUID.randomUUID().toString())
        accessTokenProvider()?.takeIf { it.isNotBlank() }?.let {
            builder.header("Authorization", "Bearer $it")
        }
        return builder
    }

    private fun parseConversation(json: JSONObject) = ConversationSummary(
        id = json.getString("id"),
        deliveryId = json.getString("deliveryId"),
        customerId = json.getString("customerId"),
        deliveryPartnerId = json.getString("deliveryPartnerId"),
        customerLanguage = json.optString("customerLanguage", "en"),
        partnerLanguage = json.optString("partnerLanguage", "hi"),
        status = json.optString("status", "ACTIVE")
    )

    private fun parseMessage(json: JSONObject): ChatMessageItem {
        val entitiesArr = json.optJSONArray("preservedEntities") ?: JSONArray()
        val entities = (0 until entitiesArr.length()).map { entitiesArr.getString(it) }
        return ChatMessageItem(
            id = json.getString("id"),
            conversationId = json.getString("conversationId"),
            deliveryId = json.getString("deliveryId"),
            senderId = json.getString("senderId"),
            senderRole = json.optString("senderRole", "CUSTOMER"),
            originalText = json.getString("originalText"),
            sourceLanguage = json.optString("sourceLanguage", "en"),
            translatedText = json.optString("translatedText", "").ifBlank { null },
            targetLanguage = json.optString("targetLanguage", "").ifBlank { null },
            translationStatus = json.optString("translationStatus", "SAME_LANGUAGE"),
            preservedEntities = entities,
            templateKey = json.optString("templateKey", "").ifBlank { null },
            deliveryStatus = json.optString("deliveryStatus", "SENT"),
            createdAt = json.optString("createdAt", "")
        )
    }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.toString())
}
