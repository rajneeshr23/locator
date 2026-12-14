package com.locator.destination.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.event.EventEnvelope;
import com.locator.destination.domain.entity.OutboxEventEntity;
import com.locator.destination.repository.OutboxEventRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class OutboxWriter {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    public <T> void enqueue(String aggregateType, UUID aggregateId, String eventType, String topic, T payload) {
        EventEnvelope<T> envelope = EventEnvelope.of(eventType, 1, aggregateId, payload);
        String json;
        try {
            json = objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event " + eventType, ex);
        }

        outboxEventRepository.save(new OutboxEventEntity(
                envelope.eventId(),
                aggregateType,
                aggregateId,
                eventType,
                envelope.eventVersion(),
                topic,
                envelope.correlationId(),
                json,
                envelope.occurredAt()
        ));
    }
}
