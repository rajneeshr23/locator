package com.locator.communication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.communication.domain.entity.ConversationEntity;
import com.locator.communication.domain.entity.MessageEntity;
import com.locator.communication.dto.MessageResponse;
import com.locator.communication.dto.SendMessageRequest;
import com.locator.communication.dto.UpdateMessageStatusRequest;
import com.locator.communication.messaging.OutboxWriter;
import com.locator.communication.repository.ConversationRepository;
import com.locator.communication.repository.MessageRepository;
import com.locator.communication.service.CommunicationService;
import com.locator.communication.translation.TranslationClient;
import com.locator.communication.translation.TranslationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommunicationServiceUnitTest {

    private ConversationRepository conversationRepository;
    private MessageRepository messageRepository;
    private TranslationClient translationClient;
    private OutboxWriter outboxWriter;
    private SimpMessagingTemplate messagingTemplate;
    private CommunicationService service;

    private final UUID convId = UUID.randomUUID();
    private final UUID deliveryId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final UUID partnerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        conversationRepository = Mockito.mock(ConversationRepository.class);
        messageRepository = Mockito.mock(MessageRepository.class);
        translationClient = Mockito.mock(TranslationClient.class);
        outboxWriter = Mockito.mock(OutboxWriter.class);
        messagingTemplate = Mockito.mock(SimpMessagingTemplate.class);
        service = new CommunicationService(
                conversationRepository,
                messageRepository,
                translationClient,
                outboxWriter,
                messagingTemplate,
                new ObjectMapper()
        );
        ReflectionTestUtils.setField(service, "messageSentTopic", "locator.communication.message-sent.v1");
        ReflectionTestUtils.setField(service, "messageStatusTopic", "locator.communication.message-status.v1");
    }

    @Test
    void sendMessagePersistsOriginalAndTranslatedTextAndGracefulFallback() {
        ConversationEntity conv = new ConversationEntity(
                convId, deliveryId, customerId, partnerId, "en", "hi", Instant.now()
        );
        LocatorUserPrincipal customer = new LocatorUserPrincipal(customerId, "cust@locator.dev", "CUSTOMER");

        when(conversationRepository.findById(convId)).thenReturn(Optional.of(conv));
        when(messageRepository.findByConversationIdAndClientMessageId(convId, "cid-1")).thenReturn(Optional.empty());
        when(translationClient.translate(any(), eq("en"), eq("hi"), any(), any(), any()))
                .thenReturn(new TranslationResult(
                        "मैं Gate 3 पर पहुँच गया हूँ",
                        "en",
                        "hi",
                        "TRANSLATED",
                        "mock",
                        List.of("Gate 3")
                ));
        when(messageRepository.save(any(MessageEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        MessageResponse ok = service.sendMessage(
                convId,
                new SendMessageRequest("I have arrived at Gate 3", null, null, List.of("Gate 3"), "arrived_at_landmark", "cid-1"),
                customer,
                "token"
        );
        assertThat(ok.originalText()).isEqualTo("I have arrived at Gate 3");
        assertThat(ok.translatedText()).contains("Gate 3");
        assertThat(ok.translationStatus()).isEqualTo("TRANSLATED");
        assertThat(ok.preservedEntities()).containsExactly("Gate 3");
        assertThat(ok.deliveryStatus()).isEqualTo("SENT");
        verify(messagingTemplate).convertAndSend(eq("/topic/conversations/" + convId), any(MessageResponse.class));

        // Simulate translation outage fallback
        when(translationClient.translate(any(), eq("en"), eq("hi"), any(), any(), any()))
                .thenReturn(TranslationResult.fallbackOriginalOnly("en", "hi", "fallback-error"));
        MessageResponse degraded = service.sendMessage(
                convId,
                new SendMessageRequest("Waiting near Gate 3", "en", "hi", List.of(), null, null),
                customer,
                "token"
        );
        assertThat(degraded.translationStatus()).isEqualTo("FALLBACK_ORIGINAL_ONLY");
        assertThat(degraded.translatedText()).isNull();
        assertThat(degraded.originalText()).isEqualTo("Waiting near Gate 3");
        assertThat(degraded.deliveryStatus()).isEqualTo("SENT");
    }

    @Test
    void forbidsNonParticipantsAndAdvancesDeliveryStatusMonotonically() {
        ConversationEntity conv = new ConversationEntity(
                convId, deliveryId, customerId, partnerId, "en", "hi", Instant.now()
        );
        UUID msgId = UUID.randomUUID();
        MessageEntity msg = new MessageEntity(
                msgId, convId, deliveryId, customerId, "CUSTOMER",
                "Gate 3", "en", null, "hi", "SAME_LANGUAGE", "none", "[]", null, null, Instant.now()
        );

        when(messageRepository.findById(msgId)).thenReturn(Optional.of(msg));
        when(conversationRepository.findById(convId)).thenReturn(Optional.of(conv));
        when(messageRepository.save(any(MessageEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        LocatorUserPrincipal stranger = new LocatorUserPrincipal(UUID.randomUUID(), "x@locator.dev", "CUSTOMER");
        assertThatThrownBy(() -> service.updateMessageStatus(msgId, new UpdateMessageStatusRequest("DELIVERED"), stranger))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("does not belong");

        LocatorUserPrincipal partner = new LocatorUserPrincipal(partnerId, "partner@locator.dev", "DELIVERY_PARTNER");
        MessageResponse delivered = service.updateMessageStatus(msgId, new UpdateMessageStatusRequest("DELIVERED"), partner);
        assertThat(delivered.deliveryStatus()).isEqualTo("DELIVERED");
        assertThat(delivered.deliveredAt()).isNotNull();

        MessageResponse read = service.updateMessageStatus(msgId, new UpdateMessageStatusRequest("READ"), partner);
        assertThat(read.deliveryStatus()).isEqualTo("READ");
        assertThat(read.readAt()).isNotNull();

        // Attempting DELIVERED after READ should not downgrade status
        MessageResponse stillRead = service.updateMessageStatus(msgId, new UpdateMessageStatusRequest("DELIVERED"), partner);
        assertThat(stillRead.deliveryStatus()).isEqualTo("READ");
    }
}
