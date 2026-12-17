package com.locator.feedback.client;

import com.locator.feedback.config.FeedbackProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

public interface GeospatialSyncClient {
    String syncVerifiedLocation(
            String targetEntityType,
            UUID targetId,
            String reason,
            String correlationId,
            String rawBearerToken
    );
}

@Component
class HttpGeospatialSyncClient implements GeospatialSyncClient {

    private static final Logger log = LoggerFactory.getLogger(HttpGeospatialSyncClient.class);

    private final RestClient restClient;

    HttpGeospatialSyncClient(FeedbackProperties properties) {
        Duration timeout = Duration.ofMillis(Math.max(500L, properties.geospatialSyncTimeoutMs()));
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
        JdkClientHttpRequestFactory rf = new JdkClientHttpRequestFactory(httpClient);
        rf.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .baseUrl(properties.geospatialServiceUrl())
                .requestFactory(rf)
                .build();
    }

    @Override
    public String syncVerifiedLocation(
            String targetEntityType,
            UUID targetId,
            String reason,
            String correlationId,
            String rawBearerToken
    ) {
        String mappedType = switch (targetEntityType == null ? "" : targetEntityType.toUpperCase()) {
            case "BUILDING", "ENTRANCE", "HANDOVER_POINT", "LANDMARK", "ACCESS_PATH" -> targetEntityType.toUpperCase();
            default -> null;
        };
        if (mappedType == null) {
            return "DEFERRED_EVENT_PUBLISHED";
        }
        if (rawBearerToken == null || rawBearerToken.isBlank()) {
            return "DEFERRED_EVENT_PUBLISHED";
        }
        try {
            Map<String, Object> body = Map.of(
                    "entityType", mappedType,
                    "entityId", targetId.toString(),
                    "status", "VERIFIED",
                    "reason", reason
            );
            restClient.patch()
                    .uri("/api/v1/geospatial/verifications")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + rawBearerToken)
                    .header("X-Correlation-Id", correlationId == null ? UUID.randomUUID().toString() : correlationId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return "APPLIED";
        } catch (Exception ex) {
            log.warn("Synchronous geospatial verification sync deferred to Kafka event for target={}: {}",
                    targetId, ex.getMessage());
            return "DEFERRED_EVENT_PUBLISHED";
        }
    }
}
