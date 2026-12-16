package com.locator.handover.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.handover.config.HandoverProperties;
import com.locator.handover.dto.response.HandoverRecommendationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Component
public class RedisRecommendationCache {

    private static final Logger log = LoggerFactory.getLogger(RedisRecommendationCache.class);
    private static final String KEY_PREFIX = "locator:handover:rec:delivery:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final HandoverProperties properties;

    public RedisRecommendationCache(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            HandoverProperties properties
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void cacheForDelivery(UUID deliveryId, HandoverRecommendationResponse response) {
        if (deliveryId == null) {
            return;
        }
        try {
            String serialized = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(
                    KEY_PREFIX + deliveryId,
                    serialized,
                    Duration.ofSeconds(Math.max(30L, properties.redisTtlSeconds()))
            );
        } catch (JsonProcessingException ex) {
            log.warn("Failed to serialize handover recommendation cache: {}", ex.getMessage());
        }
    }

    public Optional<HandoverRecommendationResponse> getForDelivery(UUID deliveryId) {
        if (deliveryId == null) {
            return Optional.empty();
        }
        String raw = redisTemplate.opsForValue().get(KEY_PREFIX + deliveryId);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(raw, HandoverRecommendationResponse.class));
        } catch (JsonProcessingException ex) {
            log.warn("Failed to deserialize handover cache for delivery {}: {}", deliveryId, ex.getMessage());
            return Optional.empty();
        }
    }

    public void evictForDelivery(UUID deliveryId) {
        if (deliveryId != null) {
            redisTemplate.delete(KEY_PREFIX + deliveryId);
        }
    }
}
