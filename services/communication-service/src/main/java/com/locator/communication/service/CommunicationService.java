package com.locator.communication.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.CorrelationIdHolder;
import com.locator.common.web.PageResponse;
import com.locator.communication.domain.entity.ConversationEntity;
import com.locator.communication.domain.entity.MessageEntity;
import com.locator.communication.dto.ConversationResponse;
import com.locator.communication.dto.CreateConversationRequest;
import com.locator.communication.dto.MessageResponse;
import com.locator.communication.dto.MessageStatusEventDto;
import com.locator.communication.dto.SendMessageRequest;
import com.locator.communication.dto.UpdateMessageStatusRequest;
import com.locator.communication.messaging.OutboxWriter;
import com.locator.communication.repository.ConversationRepository;
import com.locator.communication.repository.MessageRepository;
import com.locator.communication.translation.TranslationClient;
import com.locator.communication.translation.TranslationResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CommunicationService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final TranslationClient translationClient;
    private final OutboxWriter outboxWriter;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    @Value("${locator.kafka.topics.message-sent:locator.communication.message-sent.v1}")
    private String messageSentTopic;

    @Value("${locator.kafka.topics.message-status-updated:locator.communication.message-status.v1}")
    private String messageStatusTopic;

    public CommunicationService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            TranslationClient translationClient,
            OutboxWriter outboxWriter,
            SimpMessagingTemplate messagingTemplate,
            ObjectMapper objectMapper
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.translationClient = translationClient;
        this.outboxWriter = outboxWriter;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ConversationResult createOrGetConversation(CreateConversationRequest request, LocatorUserPrincipal principal) {
        authorizeCreateParticipants(request.customerId(), request.deliveryPartnerId(), principal);

        var existing = conversationRepository.findByDeliveryId(request.deliveryId());
        if (existing.isPresent()) {
            return new ConversationResult(toConversationResponse(existing.get()), false);
        }

        Instant now = Instant.now();
        ConversationEntity saved = conversationRepository.save(new ConversationEntity(
                UUID.randomUUID(),
                request.deliveryId(),
                request.customerId(),
                request.deliveryPartnerId(),
                normalizeLanguage(request.customerLanguage(), "en"),
                normalizeLanguage(request.partnerLanguage(), "en"),
                now
        ));
        return new ConversationResult(toConversationResponse(saved), true);
    }

    @Transactional(readOnly = true)
    public ConversationResponse getByDeliveryId(UUID deliveryId, LocatorUserPrincipal principal) {
        ConversationEntity conv = conversationRepository.findByDeliveryId(deliveryId)
                .orElseThrow(() -> LocatorException.notFound(
                        "CONVERSATION_NOT_FOUND",
                        "No conversation exists for delivery " + deliveryId));
        authorizeParticipant(conv, principal);
        return toConversationResponse(conv);
    }

    @Transactional(readOnly = true)
    public PageResponse<MessageResponse> listMessages(
            UUID conversationId,
            int page,
            int size,
            LocatorUserPrincipal principal
    ) {
        ConversationEntity conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> LocatorException.notFound(
                        "CONVERSATION_NOT_FOUND",
                        "Conversation not found: " + conversationId));
        authorizeParticipant(conv, principal);

        Page<MessageEntity> results = messageRepository.findByConversationIdOrderByCreatedAtAsc(
                conversationId,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100))
        );
        return PageResponse.of(
                results.getContent().stream().map(this::toMessageResponse).toList(),
                results.getNumber(),
                results.getSize(),
                results.getTotalElements()
        );
    }

    @Transactional
    public MessageResponse sendMessage(
            UUID conversationId,
            SendMessageRequest request,
            LocatorUserPrincipal principal,
            String rawBearerToken
    ) {
        ConversationEntity conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> LocatorException.notFound(
                        "CONVERSATION_NOT_FOUND",
                        "Conversation not found: " + conversationId));
        authorizeParticipant(conv, principal);

        if (request.clientMessageId() != null && !request.clientMessageId().isBlank()) {
            var duplicate = messageRepository.findByConversationIdAndClientMessageId(
                    conversationId,
                    request.clientMessageId().trim()
            );
            if (duplicate.isPresent()) {
                return toMessageResponse(duplicate.get());
            }
        }

        boolean senderIsCustomer = principal.userId().equals(conv.getCustomerId()) || principal.isCustomer();
        String defaultSource = senderIsCustomer ? conv.getCustomerLanguage() : conv.getPartnerLanguage();
        String defaultTarget = senderIsCustomer ? conv.getPartnerLanguage() : conv.getCustomerLanguage();

        String sourceLang = normalizeLanguage(request.sourceLanguage(), defaultSource);
        String targetLang = normalizeLanguage(request.targetLanguage(), defaultTarget);
        String correlationId = CorrelationIdHolder.getOrGenerate();

        TranslationResult translation = translationClient.translate(
                request.originalText(),
                sourceLang,
                targetLang,
                request.preserveEntities(),
                correlationId,
                rawBearerToken
        );

        Instant now = Instant.now();
        String senderRole = principal.role() == null || principal.role().isBlank() ? "CUSTOMER" : principal.role();
        MessageEntity saved = messageRepository.save(new MessageEntity(
                UUID.randomUUID(),
                conv.getId(),
                conv.getDeliveryId(),
                principal.userId(),
                senderRole,
                request.originalText(),
                translation.detectedSourceLanguage(),
                translation.translatedText(),
                translation.targetLanguage(),
                translation.status(),
                translation.provider(),
                writeEntitiesJson(translation.preservedEntities()),
                request.templateKey(),
                request.clientMessageId() == null ? null : request.clientMessageId().trim(),
                now
        ));

        conv.touch(now);
        conversationRepository.save(conv);

        MessageResponse response = toMessageResponse(saved);
        outboxWriter.enqueue(
                "CommunicationConversation",
                conv.getId(),
                "CommunicationMessageSent",
                1,
                messageSentTopic,
                Map.of(
                        "messageId", response.id(),
                        "conversationId", response.conversationId(),
                        "deliveryId", response.deliveryId(),
                        "senderId", response.senderId(),
                        "sourceLanguage", response.sourceLanguage(),
                        "targetLanguage", response.targetLanguage() == null ? "" : response.targetLanguage(),
                        "translationStatus", response.translationStatus(),
                        "deliveryStatus", response.deliveryStatus()
                )
        );

        messagingTemplate.convertAndSend("/topic/conversations/" + conv.getId(), response);
        return response;
    }

    @Transactional
    public MessageResponse updateMessageStatus(
            UUID messageId,
            UpdateMessageStatusRequest request,
            LocatorUserPrincipal principal
    ) {
        MessageEntity message = messageRepository.findById(messageId)
                .orElseThrow(() -> LocatorException.notFound("MESSAGE_NOT_FOUND", "Message not found: " + messageId));
        ConversationEntity conv = conversationRepository.findById(message.getConversationId())
                .orElseThrow(() -> LocatorException.notFound(
                        "CONVERSATION_NOT_FOUND",
                        "Conversation not found: " + message.getConversationId()));
        authorizeParticipant(conv, principal);

        Instant now = Instant.now();
        if ("DELIVERED".equals(request.status())) {
            message.markDelivered(now);
        } else if ("READ".equals(request.status())) {
            message.markRead(now);
        }
        MessageEntity saved = messageRepository.save(message);
        MessageResponse response = toMessageResponse(saved);

        MessageStatusEventDto statusEvent = new MessageStatusEventDto(
                saved.getId(),
                saved.getConversationId(),
                saved.getDeliveryId(),
                saved.getDeliveryStatus(),
                saved.getDeliveredAt(),
                saved.getReadAt(),
                now
        );

        outboxWriter.enqueue(
                "CommunicationMessage",
                saved.getId(),
                "MessageStatusUpdated",
                1,
                messageStatusTopic,
                statusEvent
        );

        messagingTemplate.convertAndSend("/topic/conversations/" + conv.getId() + "/status", statusEvent);
        messagingTemplate.convertAndSend("/topic/conversations/" + conv.getId(), response);
        return response;
    }

    private void authorizeCreateParticipants(UUID customerId, UUID partnerId, LocatorUserPrincipal principal) {
        if (principal.isAdmin()) {
            return;
        }
        if (!principal.userId().equals(customerId) && !principal.userId().equals(partnerId)) {
            throw LocatorException.forbidden(
                    "FORBIDDEN_CONVERSATION",
                    "Authenticated user must be either the customer or delivery partner of the conversation");
        }
    }

    private void authorizeParticipant(ConversationEntity conv, LocatorUserPrincipal principal) {
        if (principal.isAdmin()) {
            return;
        }
        if (!principal.userId().equals(conv.getCustomerId())
                && !principal.userId().equals(conv.getDeliveryPartnerId())) {
            throw LocatorException.forbidden(
                    "FORBIDDEN_CONVERSATION",
                    "User does not belong to conversation " + conv.getId());
        }
    }

    private ConversationResponse toConversationResponse(ConversationEntity entity) {
        return new ConversationResponse(
                entity.getId(),
                entity.getDeliveryId(),
                entity.getCustomerId(),
                entity.getDeliveryPartnerId(),
                entity.getCustomerLanguage(),
                entity.getPartnerLanguage(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private MessageResponse toMessageResponse(MessageEntity entity) {
        return new MessageResponse(
                entity.getId(),
                entity.getConversationId(),
                entity.getDeliveryId(),
                entity.getSenderId(),
                entity.getSenderRole(),
                entity.getOriginalText(),
                entity.getSourceLanguage(),
                entity.getTranslatedText(),
                entity.getTargetLanguage(),
                entity.getTranslationStatus(),
                entity.getTranslationProvider(),
                readEntitiesJson(entity.getPreservedEntitiesJson()),
                entity.getTemplateKey(),
                entity.getDeliveryStatus(),
                entity.getDeliveredAt(),
                entity.getReadAt(),
                entity.getCreatedAt()
        );
    }

    private String writeEntitiesJson(List<String> entities) {
        try {
            return objectMapper.writeValueAsString(entities == null ? List.of() : entities);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<String> readEntitiesJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static String normalizeLanguage(String lang, String fallback) {
        if (lang == null || lang.isBlank()) {
            return fallback;
        }
        return lang.trim().toLowerCase();
    }

    public record ConversationResult(ConversationResponse conversation, boolean created) {
    }
}
