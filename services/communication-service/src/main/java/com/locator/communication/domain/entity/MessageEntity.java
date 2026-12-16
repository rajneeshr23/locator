package com.locator.communication.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "messages")
public class MessageEntity {

    @Id
    private UUID id;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(name = "delivery_id", nullable = false)
    private UUID deliveryId;

    @Column(name = "sender_id", nullable = false)
    private UUID senderId;

    @Column(name = "sender_role", nullable = false)
    private String senderRole;

    @Column(name = "original_text", nullable = false, length = 2000)
    private String originalText;

    @Column(name = "source_language", nullable = false)
    private String sourceLanguage;

    @Column(name = "translated_text", length = 2000)
    private String translatedText;

    @Column(name = "target_language")
    private String targetLanguage;

    @Column(name = "translation_status", nullable = false)
    private String translationStatus;

    @Column(name = "translation_provider")
    private String translationProvider;

    @Column(name = "preserved_entities_json", nullable = false, columnDefinition = "TEXT")
    private String preservedEntitiesJson = "[]";

    @Column(name = "template_key")
    private String templateKey;

    @Column(name = "delivery_status", nullable = false)
    private String deliveryStatus = "SENT";

    @Column(name = "client_message_id")
    private String clientMessageId;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected MessageEntity() {
    }

    public MessageEntity(
            UUID id,
            UUID conversationId,
            UUID deliveryId,
            UUID senderId,
            String senderRole,
            String originalText,
            String sourceLanguage,
            String translatedText,
            String targetLanguage,
            String translationStatus,
            String translationProvider,
            String preservedEntitiesJson,
            String templateKey,
            String clientMessageId,
            Instant createdAt
    ) {
        this.id = id;
        this.conversationId = conversationId;
        this.deliveryId = deliveryId;
        this.senderId = senderId;
        this.senderRole = senderRole;
        this.originalText = originalText;
        this.sourceLanguage = sourceLanguage;
        this.translatedText = translatedText;
        this.targetLanguage = targetLanguage;
        this.translationStatus = translationStatus;
        this.translationProvider = translationProvider;
        this.preservedEntitiesJson = preservedEntitiesJson == null ? "[]" : preservedEntitiesJson;
        this.templateKey = templateKey;
        this.deliveryStatus = "SENT";
        this.clientMessageId = clientMessageId;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getConversationId() { return conversationId; }
    public UUID getDeliveryId() { return deliveryId; }
    public UUID getSenderId() { return senderId; }
    public String getSenderRole() { return senderRole; }
    public String getOriginalText() { return originalText; }
    public String getSourceLanguage() { return sourceLanguage; }
    public String getTranslatedText() { return translatedText; }
    public String getTargetLanguage() { return targetLanguage; }
    public String getTranslationStatus() { return translationStatus; }
    public String getTranslationProvider() { return translationProvider; }
    public String getPreservedEntitiesJson() { return preservedEntitiesJson; }
    public String getTemplateKey() { return templateKey; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public String getClientMessageId() { return clientMessageId; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public Instant getReadAt() { return readAt; }
    public Instant getCreatedAt() { return createdAt; }

    public void markDelivered(Instant now) {
        if ("SENT".equals(this.deliveryStatus)) {
            this.deliveryStatus = "DELIVERED";
            this.deliveredAt = now;
        } else if (this.deliveredAt == null) {
            this.deliveredAt = now;
        }
    }

    public void markRead(Instant now) {
        if (this.deliveredAt == null) {
            this.deliveredAt = now;
        }
        this.deliveryStatus = "READ";
        this.readAt = now;
    }
}
