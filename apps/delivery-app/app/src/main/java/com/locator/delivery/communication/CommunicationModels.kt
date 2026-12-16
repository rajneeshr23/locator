package com.locator.delivery.communication

enum class WebSocketConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

data class ConversationSummary(
    val id: String,
    val deliveryId: String,
    val customerId: String,
    val deliveryPartnerId: String,
    val customerLanguage: String,
    val partnerLanguage: String,
    val status: String
)

data class ChatMessageItem(
    val id: String,
    val conversationId: String,
    val deliveryId: String,
    val senderId: String,
    val senderRole: String,
    val originalText: String,
    val sourceLanguage: String,
    val translatedText: String?,
    val targetLanguage: String?,
    val translationStatus: String,
    val preservedEntities: List<String> = emptyList(),
    val templateKey: String? = null,
    val deliveryStatus: String,
    val createdAt: String
)

data class ChatMessageStatusUpdate(
    val messageId: String,
    val conversationId: String,
    val deliveryStatus: String
)

data class DeliveryTemplateOption(
    val key: String,
    val category: String,
    val language: String,
    val template: String,
    val renderedText: String?
)

data class SpeechTranslateResult(
    val originalText: String?,
    val translatedText: String?,
    val detectedSourceLanguage: String?,
    val targetLanguage: String,
    val provider: String,
    val preservedEntities: List<String> = emptyList(),
    val textFallbackRequired: Boolean,
    val fallbackReason: String?
)
