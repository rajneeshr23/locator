package com.locator.geospatial.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.geospatial.domain.entity.ProcessedEventEntity;
import com.locator.geospatial.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Component
@ConditionalOnProperty(prefix = "locator.kafka", name = "enabled", havingValue = "true")
public class IncorrectEntranceEventListener {

    private static final Logger log = LoggerFactory.getLogger(IncorrectEntranceEventListener.class);

    private final ProcessedEventRepository processedEventRepository;
    private final ObjectMapper objectMapper;

    public IncorrectEntranceEventListener(
            ProcessedEventRepository processedEventRepository,
            ObjectMapper objectMapper
    ) {
        this.processedEventRepository = processedEventRepository;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${locator.kafka.topics.incorrect-entrance-reported}")
    @Transactional
    public void onIncorrectEntranceReported(String rawMessage) {
        try {
            JsonNode envelope = objectMapper.readTree(rawMessage);
            UUID eventId = UUID.fromString(envelope.path("eventId").asText());
            if (processedEventRepository.existsById(eventId)) {
                return;
            }
            String eventType = envelope.path("eventType").asText("IncorrectEntranceReported");
            JsonNode payload = envelope.path("payload");
            log.info("Logged feedback eventId={} buildingId={} entranceId={}",
                    eventId,
                    payload.path("buildingId").asText(null),
                    payload.path("entranceId").asText(null));
            processedEventRepository.save(new ProcessedEventEntity(eventId, eventType, Instant.now()));
        } catch (Exception ex) {
            log.warn("Failed to process IncorrectEntranceReported event", ex);
        }
    }
}
