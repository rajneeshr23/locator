package com.locator.communication.messaging;

import com.locator.communication.domain.entity.OutboxEventEntity;
import com.locator.communication.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "locator.outbox.relay-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${locator.outbox.batch-size:50}")
    private int batchSize;

    @Value("${locator.outbox.max-retries:10}")
    private int maxRetries;

    public OutboxRelayScheduler(
            OutboxEventRepository outboxEventRepository,
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelayString = "${locator.outbox.poll-interval-ms:1000}")
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEventEntity> pending = outboxEventRepository.findByStatusOrderByCreatedAtAsc(
                "PENDING",
                PageRequest.of(0, batchSize)
        );
        for (OutboxEventEntity event : pending) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getAggregateId().toString(), event.getPayload())
                        .get(5, TimeUnit.SECONDS);
                event.markPublished(Instant.now());
            } catch (Exception ex) {
                log.warn("Failed to relay communication outbox event {} (attempt {}): {}",
                        event.getId(), event.getRetryCount() + 1, ex.getMessage());
                event.markFailure(ex.getMessage(), maxRetries);
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            outboxEventRepository.save(event);
        }
    }
}
