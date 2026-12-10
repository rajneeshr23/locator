package com.locator.common.event;

import com.locator.common.web.CorrelationIdHolder;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Standard versioned Kafka event envelope matching shared/event-schemas/common/event-envelope.v1.schema.json.
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int eventVersion,
        Instant occurredAt,
        String aggregateId,
        String correlationId,
        T payload
) {
    public EventEnvelope {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
        if (eventVersion < 1) {
            throw new IllegalArgumentException("eventVersion must be >= 1");
        }
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        Objects.requireNonNull(aggregateId, "aggregateId must not be null");
        Objects.requireNonNull(correlationId, "correlationId must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
    }

    public static <T> EventEnvelope<T> of(String eventType, int eventVersion, UUID aggregateId, T payload) {
        return new EventEnvelope<>(
                UUID.randomUUID(),
                eventType,
                eventVersion,
                Instant.now(),
                aggregateId.toString(),
                CorrelationIdHolder.getOrGenerate(),
                payload
        );
    }
}
