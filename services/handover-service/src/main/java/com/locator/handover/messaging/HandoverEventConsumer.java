package com.locator.handover.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.handover.domain.entity.HandoverFeedbackSignalEntity;
import com.locator.handover.domain.entity.ProcessedEventEntity;
import com.locator.handover.domain.entity.VisualCueSummaryEntity;
import com.locator.handover.repository.HandoverFeedbackSignalRepository;
import com.locator.handover.repository.ProcessedEventRepository;
import com.locator.handover.repository.VisualCueSummaryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Idempotently consumes Vision AI, HandoverCompleted, and IncorrectEntranceReported events
 * to maintain factual historical feedback and visual cue summaries without mutating geospatial tables.
 */
@Component
@ConditionalOnProperty(name = "locator.handover.kafka-consumers-enabled", havingValue = "true", matchIfMissing = true)
public class HandoverEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(HandoverEventConsumer.class);

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final VisualCueSummaryRepository visualCueSummaryRepository;
    private final HandoverFeedbackSignalRepository feedbackSignalRepository;

    public HandoverEventConsumer(
            ObjectMapper objectMapper,
            ProcessedEventRepository processedEventRepository,
            VisualCueSummaryRepository visualCueSummaryRepository,
            HandoverFeedbackSignalRepository feedbackSignalRepository
    ) {
        this.objectMapper = objectMapper;
        this.processedEventRepository = processedEventRepository;
        this.visualCueSummaryRepository = visualCueSummaryRepository;
        this.feedbackSignalRepository = feedbackSignalRepository;
    }

    @KafkaListener(topics = "${locator.kafka.topics.vision-analysis-completed:locator.vision.analysis-completed.v1}")
    @Transactional
    public void onImageAnalysisCompleted(String rawMessage) {
        JsonNode root = parseEvent(rawMessage);
        if (root == null) {
            return;
        }
        UUID eventId = uuidOrNull(root.path("eventId"));
        if (eventId == null || processedEventRepository.existsById(eventId)) {
            return;
        }
        JsonNode payload = root.path("payload");
        if (!"COMPLETED".equals(payload.path("status").asText())) {
            processedEventRepository.save(new ProcessedEventEntity(eventId, "ImageAnalysisCompleted", Instant.now()));
            return;
        }

        UUID mediaId = uuidOrNull(payload.path("imageId"));
        if (mediaId != null) {
            visualCueSummaryRepository.save(new VisualCueSummaryEntity(
                    mediaId,
                    uuidOrNull(payload.path("destinationId")),
                    uuidOrNull(payload.path("entranceId")),
                    payload.path("landmarks").toString(),
                    payload.path("detectedText").toString(),
                    textOrNull(payload.path("description")),
                    payload.hasNonNull("confidence") ? payload.get("confidence").asDouble() : null,
                    Instant.now()
            ));
        }
        processedEventRepository.save(new ProcessedEventEntity(eventId, "ImageAnalysisCompleted", Instant.now()));
    }

    @KafkaListener(topics = "${locator.kafka.topics.handover-completed:locator.delivery.handover-completed.v1}")
    @Transactional
    public void onHandoverCompleted(String rawMessage) {
        JsonNode root = parseEvent(rawMessage);
        if (root == null) {
            return;
        }
        UUID eventId = uuidOrNull(root.path("eventId"));
        if (eventId == null || processedEventRepository.existsById(eventId)) {
            return;
        }
        UUID handoverPointId = uuidOrNull(root.path("payload").path("handoverPointId"));
        if (handoverPointId != null) {
            Instant now = Instant.now();
            HandoverFeedbackSignalEntity signal = feedbackSignalRepository.findById(handoverPointId)
                    .orElseGet(() -> new HandoverFeedbackSignalEntity(handoverPointId, now));
            signal.incrementSuccessful(now);
            feedbackSignalRepository.save(signal);
        }
        processedEventRepository.save(new ProcessedEventEntity(eventId, "HandoverCompleted", Instant.now()));
    }

    @KafkaListener(topics = "${locator.kafka.topics.incorrect-entrance-reported:locator.feedback.incorrect-entrance.v1}")
    @Transactional
    public void onIncorrectEntranceReported(String rawMessage) {
        JsonNode root = parseEvent(rawMessage);
        if (root == null) {
            return;
        }
        UUID eventId = uuidOrNull(root.path("eventId"));
        if (eventId == null || processedEventRepository.existsById(eventId)) {
            return;
        }
        UUID entranceId = uuidOrNull(root.path("payload").path("entranceId"));
        if (entranceId != null) {
            Instant now = Instant.now();
            HandoverFeedbackSignalEntity signal = feedbackSignalRepository.findById(entranceId)
                    .orElseGet(() -> new HandoverFeedbackSignalEntity(entranceId, now));
            signal.incrementIncorrect(now);
            feedbackSignalRepository.save(signal);
        }
        processedEventRepository.save(new ProcessedEventEntity(eventId, "IncorrectEntranceReported", Instant.now()));
    }

    private JsonNode parseEvent(String raw) {
        try {
            return objectMapper.readTree(raw);
        } catch (Exception ex) {
            log.warn("Failed to parse Kafka event JSON: {}", ex.getMessage());
            return null;
        }
    }

    private UUID uuidOrNull(JsonNode node) {
        if (node == null || node.isNull() || node.asText().isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(node.asText());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isNull() || node.asText().isBlank()) {
            return null;
        }
        return node.asText();
    }
}
