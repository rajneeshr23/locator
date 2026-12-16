package com.locator.communication.translation;

import com.locator.communication.config.CommunicationProperties;
import com.locator.proto.translation.v1.TranslateTextRequest;
import com.locator.proto.translation.v1.TranslateTextResponse;
import com.locator.proto.translation.v1.TranslationServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
public class TranslationGatewayClient implements TranslationClient {

    private static final Logger log = LoggerFactory.getLogger(TranslationGatewayClient.class);

    private final CommunicationProperties properties;
    private final RestClient restClient;
    private volatile ManagedChannel grpcChannel;

    public TranslationGatewayClient(CommunicationProperties properties) {
        this.properties = properties;
        int timeoutMs = (int) Math.max(500L, properties.translationTimeoutMs());
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(timeoutMs);
        rf.setReadTimeout(timeoutMs);
        this.restClient = RestClient.builder()
                .baseUrl(properties.translationServiceUrl())
                .requestFactory(rf)
                .build();
    }

    @Override
    public TranslationResult translate(
            String originalText,
            String sourceLanguage,
            String targetLanguage,
            List<String> preserveEntities,
            String correlationId,
            String rawBearerToken
    ) {
        String resolvedSource = sourceLanguage == null || sourceLanguage.isBlank() ? "en" : sourceLanguage.trim().toLowerCase();
        String resolvedTarget = targetLanguage == null || targetLanguage.isBlank() ? resolvedSource : targetLanguage.trim().toLowerCase();

        if (resolvedSource.equals(resolvedTarget)) {
            return TranslationResult.sameLanguage(resolvedSource, resolvedTarget);
        }

        if (properties.translationGrpcEnabled()) {
            try {
                TranslateTextRequest.Builder req = TranslateTextRequest.newBuilder()
                        .setText(originalText)
                        .setTargetLanguage(resolvedTarget)
                        .setCorrelationId(correlationId == null ? "" : correlationId);
                if (sourceLanguage != null && !sourceLanguage.isBlank()) {
                    req.setSourceLanguage(resolvedSource);
                }
                if (preserveEntities != null && !preserveEntities.isEmpty()) {
                    req.addAllPreserveEntities(preserveEntities);
                }

                TranslateTextResponse resp = TranslationServiceGrpc.newBlockingStub(getOrCreateChannel())
                        .withDeadlineAfter(Math.max(500L, properties.translationTimeoutMs()), TimeUnit.MILLISECONDS)
                        .translateText(req.build());

                return new TranslationResult(
                        resp.getTranslatedText(),
                        resp.getDetectedSourceLanguage(),
                        resp.getTargetLanguage(),
                        "TRANSLATED",
                        resp.getProvider(),
                        resp.getPreservedEntitiesList()
                );
            } catch (Exception grpcEx) {
                log.warn("gRPC translation failed for correlationId={}, attempting HTTP fallback or original-only: {}",
                        correlationId, grpcEx.getMessage());
            }
        }

        return translateViaHttpOrFallback(
                originalText,
                resolvedSource,
                resolvedTarget,
                preserveEntities,
                correlationId,
                rawBearerToken
        );
    }

    private TranslationResult translateViaHttpOrFallback(
            String originalText,
            String resolvedSource,
            String resolvedTarget,
            List<String> preserveEntities,
            String correlationId,
            String rawBearerToken
    ) {
        if (rawBearerToken == null || rawBearerToken.isBlank() || properties.translationServiceUrl() == null) {
            return TranslationResult.fallbackOriginalOnly(resolvedSource, resolvedTarget, "fallback-unavailable");
        }
        try {
            Map<String, Object> body = Map.of(
                    "text", originalText,
                    "sourceLanguage", resolvedSource,
                    "targetLanguage", resolvedTarget,
                    "preserveEntities", preserveEntities == null ? List.of() : preserveEntities
            );
            Map<String, Object> response = restClient.post()
                    .uri("/api/v1/translations/text")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + rawBearerToken)
                    .header("X-Correlation-Id", correlationId == null ? "" : correlationId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (response == null || response.get("translatedText") == null) {
                return TranslationResult.fallbackOriginalOnly(resolvedSource, resolvedTarget, "fallback-empty");
            }
            @SuppressWarnings("unchecked")
            List<String> entities = response.get("preservedEntities") instanceof List<?> rawList
                    ? rawList.stream().map(Object::toString).toList()
                    : List.of();
            return new TranslationResult(
                    response.get("translatedText").toString(),
                    String.valueOf(response.getOrDefault("detectedSourceLanguage", resolvedSource)),
                    String.valueOf(response.getOrDefault("targetLanguage", resolvedTarget)),
                    "TRANSLATED",
                    String.valueOf(response.getOrDefault("provider", "http")),
                    entities
            );
        } catch (Exception httpEx) {
            log.warn("HTTP translation fallback failed for correlationId={}: {}", correlationId, httpEx.getMessage());
            return TranslationResult.fallbackOriginalOnly(resolvedSource, resolvedTarget, "fallback-error");
        }
    }

    private ManagedChannel getOrCreateChannel() {
        ManagedChannel current = grpcChannel;
        if (current == null || current.isShutdown()) {
            synchronized (this) {
                if (grpcChannel == null || grpcChannel.isShutdown()) {
                    grpcChannel = ManagedChannelBuilder
                            .forTarget(properties.translationGrpcTarget())
                            .usePlaintext()
                            .build();
                }
                current = grpcChannel;
            }
        }
        return current;
    }

    @PreDestroy
    public void shutdown() {
        ManagedChannel channel = grpcChannel;
        if (channel != null && !channel.isShutdown()) {
            channel.shutdownNow();
        }
    }
}
