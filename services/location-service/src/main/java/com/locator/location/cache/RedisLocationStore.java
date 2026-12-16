package com.locator.location.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.location.config.LocationProperties;
import com.locator.location.estimation.PartnerLocationState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Component
public class RedisLocationStore {

    private static final Logger log = LoggerFactory.getLogger(RedisLocationStore.class);
    private static final String PARTNER_KEY_PREFIX = "locator:location:partner:";
    private static final String DELIVERY_KEY_PREFIX = "locator:location:delivery:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final LocationProperties properties;

    public RedisLocationStore(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            LocationProperties properties
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void saveLiveState(PartnerLocationState state) {
        String serialized;
        try {
            serialized = objectMapper.writeValueAsString(state);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize partner location state", ex);
        }
        Duration ttl = Duration.ofSeconds(Math.max(30, properties.redisTtlSeconds()));
        redisTemplate.opsForValue().set(partnerKey(state.partnerId()), serialized, ttl);
        redisTemplate.opsForValue().set(deliveryKey(state.deliveryId()), serialized, ttl);
    }

    public Optional<PartnerLocationState> getPartnerLatest(UUID partnerId) {
        return readState(partnerKey(partnerId));
    }

    public Optional<PartnerLocationState> getDeliveryLive(UUID deliveryId) {
        return readState(deliveryKey(deliveryId));
    }

    private Optional<PartnerLocationState> readState(String key) {
        String raw = redisTemplate.opsForValue().get(key);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(raw, PartnerLocationState.class));
        } catch (JsonProcessingException ex) {
            log.warn("Corrupt cached location state under key {}: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    private String partnerKey(UUID partnerId) {
        return PARTNER_KEY_PREFIX + partnerId + ":latest";
    }

    private String deliveryKey(UUID deliveryId) {
        return DELIVERY_KEY_PREFIX + deliveryId + ":live";
    }
}
