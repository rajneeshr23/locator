package com.locator.navigation.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.navigation.config.NavigationProperties;
import com.locator.navigation.dto.response.RouteResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Component
public class RedisRouteCache {

    private static final Logger log = LoggerFactory.getLogger(RedisRouteCache.class);
    private static final String ROUTE_KEY_PREFIX = "locator:navigation:route:";
    private static final String DELIVERY_ACTIVE_PREFIX = "locator:navigation:delivery:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final NavigationProperties properties;

    public RedisRouteCache(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            NavigationProperties properties
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void cacheRoute(RouteResponse route) {
        String serialized;
        try {
            serialized = objectMapper.writeValueAsString(route);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize RouteResponse", ex);
        }
        Duration ttl = Duration.ofSeconds(Math.max(30, properties.redisTtlSeconds()));
        redisTemplate.opsForValue().set(routeKey(route.id()), serialized, ttl);
        if (route.active()) {
            redisTemplate.opsForValue().set(deliveryKey(route.deliveryId()), serialized, ttl);
        }
    }

    public Optional<RouteResponse> getRoute(UUID routeId) {
        return read(routeKey(routeId));
    }

    public Optional<RouteResponse> getActiveDeliveryRoute(UUID deliveryId) {
        return read(deliveryKey(deliveryId));
    }

    private Optional<RouteResponse> read(String key) {
        String raw = redisTemplate.opsForValue().get(key);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(raw, RouteResponse.class));
        } catch (JsonProcessingException ex) {
            log.warn("Failed to deserialize cached route under {}: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    private String routeKey(UUID routeId) {
        return ROUTE_KEY_PREFIX + routeId;
    }

    private String deliveryKey(UUID deliveryId) {
        return DELIVERY_ACTIVE_PREFIX + deliveryId + ":active";
    }
}
