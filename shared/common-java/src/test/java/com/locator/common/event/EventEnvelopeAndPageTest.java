package com.locator.common.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.locator.common.web.CorrelationIdHolder;
import com.locator.common.web.PageResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EventEnvelopeAndPageTest {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @AfterEach
    void tearDown() {
        CorrelationIdHolder.clear();
    }

    @Test
    void serializesEventEnvelopeWithIsoTimestampAndActiveCorrelationId() throws Exception {
        String correlationId = UUID.randomUUID().toString();
        CorrelationIdHolder.set(correlationId);
        UUID aggregateId = UUID.randomUUID();

        EventEnvelope<Map<String, Object>> envelope = EventEnvelope.of(
                "DestinationCreated",
                1,
                aggregateId,
                Map.of("destinationId", aggregateId.toString(), "latitude", 12.9716, "longitude", 77.5946)
        );

        String json = objectMapper.writeValueAsString(envelope);
        JsonNode root = objectMapper.readTree(json);

        assertThat(root.get("eventType").asText()).isEqualTo("DestinationCreated");
        assertThat(root.get("eventVersion").asInt()).isEqualTo(1);
        assertThat(root.get("aggregateId").asText()).isEqualTo(aggregateId.toString());
        assertThat(root.get("correlationId").asText()).isEqualTo(correlationId);
        assertThat(root.get("occurredAt").asText()).matches("^\\d{4}-\\d{2}-\\d{2}T.*Z$");
    }

    @Test
    void computesPaginationMetadataAccurately() {
        PageResponse<String> page = PageResponse.of(List.of("a", "b"), 1, 2, 5);

        assertThat(page.items()).containsExactly("a", "b");
        assertThat(page.pagination().totalPages()).isEqualTo(3);
        assertThat(page.pagination().hasNext()).isTrue();
        assertThat(page.pagination().hasPrevious()).isTrue();
    }
}
