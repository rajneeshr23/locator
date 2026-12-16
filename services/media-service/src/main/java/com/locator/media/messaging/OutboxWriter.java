package com.locator.media.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.event.EventEnvelope;
import com.locator.media.domain.entity.OutboxEventEntity;
import com.locator.media.repository.OutboxEventRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class OutboxWriter {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    public <T> void enqueue(
            String aggregateType,
            UUID aggregateId,
            String eventType,
            int eventVersion,
            String topic,
            T payload
    ) {
        EventEnvelope<T> envelope = EventEnvelope.of(eventType, eventVersion, aggregateId, payload);
        String serialized;
        try {
            serialized = objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event " + eventType, ex);
        }

        OutboxEventEntity entry = new OutboxEventEntity(
                envelope.eventId(),
                aggregateType,
                aggregateId,
                eventType,
                eventVersion,
                topic,
                envelope.correlationId(),
                serialized,
                Instant.now()
        );
        outboxEventRepository.save(entry);
    }
}
