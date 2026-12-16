package com.locator.handover;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.handover.repository.HandoverFeedbackSignalRepository;
import com.locator.handover.repository.HandoverRecommendationRepository;
import com.locator.handover.repository.HandoverSelectionRepository;
import com.locator.handover.repository.OutboxEventRepository;
import com.locator.handover.repository.ProcessedEventRepository;
import com.locator.handover.repository.VisualCueSummaryRepository;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class HandoverServiceIntegrationTest {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();
    private static final UUID DELIVERY_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID DEST_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID BUILDING_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID RESTRICTED_HP_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID SAFE_HP_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

    private static HttpServer upstreamStubServer;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("locator_handover")
            .withUsername("handover_user")
            .withPassword("handover_test_pw");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4.2-alpine")
            .withExposedPorts(6379)
            .waitingFor(Wait.forListeningPort());

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.1");

    @BeforeAll
    static void startUpstreamStubs() throws Exception {
        upstreamStubServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstreamStubServer.createContext("/api/v1/deliveries/", exchange -> {
            String body = """
                    {
                      "id": "%s",
                      "destinationId": "%s",
                      "selectedHandoverPointId": "%s"
                    }
                    """.formatted(DELIVERY_ID, DEST_ID, RESTRICTED_HP_ID);
            writeJson(exchange, body);
        });
        upstreamStubServer.createContext("/api/v1/destinations/", exchange -> {
            String body = """
                    {
                      "id": "%s",
                      "buildingId": "%s",
                      "coordinate": {"latitude": 12.9716, "longitude": 77.5946},
                      "preferredHandoverPointId": "%s"
                    }
                    """.formatted(DEST_ID, BUILDING_ID, RESTRICTED_HP_ID);
            writeJson(exchange, body);
        });
        upstreamStubServer.createContext("/api/v1/geospatial/buildings/", exchange -> {
            String body = """
                    {
                      "building": {"id": "%s", "name": "Emerald Court"},
                      "handoverPoints": [
                        {
                          "id": "%s",
                          "buildingId": "%s",
                          "name": "Closed Side Gate",
                          "pointType": "PICKUP_ZONE",
                          "coordinate": {"latitude": 12.9717, "longitude": 77.5947},
                          "verificationStatus": "VERIFIED",
                          "accessible": true,
                          "restricted": true,
                          "restrictions": ["Gate closed for maintenance"]
                        },
                        {
                          "id": "%s",
                          "buildingId": "%s",
                          "name": "Main Security Cabin",
                          "pointType": "SECURITY_CABIN",
                          "coordinate": {"latitude": 12.9716, "longitude": 77.5946},
                          "verificationStatus": "VERIFIED",
                          "accessible": true,
                          "restricted": false,
                          "navigationInstructions": "Drop parcel at desk beside Gate 1"
                        }
                      ],
                      "entrances": []
                    }
                    """.formatted(BUILDING_ID, RESTRICTED_HP_ID, BUILDING_ID, SAFE_HP_ID, BUILDING_ID);
            writeJson(exchange, body);
        });
        upstreamStubServer.start();
    }

    private static void writeJson(com.sun.net.httpserver.HttpExchange exchange, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    @AfterAll
    static void stopUpstreamStubs() {
        if (upstreamStubServer != null) {
            upstreamStubServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        String stubBase = "http://127.0.0.1:" + upstreamStubServer.getAddress().getPort();
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("locator.handover.delivery-service-url", () -> stubBase);
        registry.add("locator.handover.destination-service-url", () -> stubBase);
        registry.add("locator.handover.geospatial-service-url", () -> stubBase);
        registry.add("locator.security.jwt.public-key-pem", () -> toPublicPem(RSA_KEY_PAIR));
        registry.add("locator.outbox.poll-interval-ms", () -> "200");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private HandoverRecommendationRepository recommendationRepository;

    @Autowired
    private HandoverSelectionRepository selectionRepository;

    @Autowired
    private HandoverFeedbackSignalRepository feedbackSignalRepository;

    @Autowired
    private VisualCueSummaryRepository visualCueSummaryRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @BeforeEach
    void cleanDb() {
        outboxEventRepository.deleteAll();
        selectionRepository.deleteAll();
        recommendationRepository.deleteAll();
        feedbackSignalRepository.deleteAll();
        visualCueSummaryRepository.deleteAll();
        processedEventRepository.deleteAll();
    }

    @Test
    void consumesEventsIdempotentlyOverridesRestrictedPreferenceRecommendsAndSelects() throws Exception {
        mockMvc.perform(get("/api/v1/handover/recommendations/{deliveryId}", DELIVERY_ID))
                .andExpect(status().isUnauthorized());

        UUID visionEventId = UUID.randomUUID();
        UUID handoverDoneEventId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();

        try (KafkaProducer<String, String> producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class
        ))) {
            String visionEvent = objectMapper.writeValueAsString(Map.of(
                    "eventId", visionEventId.toString(),
                    "eventType", "ImageAnalysisCompleted",
                    "eventVersion", 1,
                    "occurredAt", Instant.now().toString(),
                    "aggregateId", mediaId.toString(),
                    "correlationId", UUID.randomUUID().toString(),
                    "payload", Map.of(
                            "imageId", mediaId.toString(),
                            "destinationId", DEST_ID.toString(),
                            "entranceId", SAFE_HP_ID.toString(),
                            "provider", "mock",
                            "status", "COMPLETED",
                            "landmarks", List.of("Security Cabin"),
                            "detectedText", List.of("GATE 1"),
                            "description", "Verified Gate 1 cabin signboard",
                            "confidence", 0.92,
                            "completedAt", Instant.now().toString()
                    )
            ));
            // Publish twice to verify idempotency via processed_events
            producer.send(new ProducerRecord<>("locator.vision.analysis-completed.v1", mediaId.toString(), visionEvent)).get();
            producer.send(new ProducerRecord<>("locator.vision.analysis-completed.v1", mediaId.toString(), visionEvent)).get();

            String completedEvent = objectMapper.writeValueAsString(Map.of(
                    "eventId", handoverDoneEventId.toString(),
                    "eventType", "HandoverCompleted",
                    "eventVersion", 1,
                    "occurredAt", Instant.now().toString(),
                    "aggregateId", DELIVERY_ID.toString(),
                    "correlationId", UUID.randomUUID().toString(),
                    "payload", Map.of(
                            "deliveryId", DELIVERY_ID.toString(),
                            "destinationId", DEST_ID.toString(),
                            "deliveryPartnerId", UUID.randomUUID().toString(),
                            "handoverPointId", SAFE_HP_ID.toString(),
                            "confirmedManually", true,
                            "completedAt", Instant.now().toString()
                    )
            ));
            producer.send(new ProducerRecord<>("locator.delivery.handover-completed.v1", DELIVERY_ID.toString(), completedEvent)).get();
            producer.send(new ProducerRecord<>("locator.delivery.handover-completed.v1", DELIVERY_ID.toString(), completedEvent)).get();
        }

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(processedEventRepository.existsById(visionEventId)).isTrue();
            assertThat(processedEventRepository.existsById(handoverDoneEventId)).isTrue();
            assertThat(feedbackSignalRepository.findById(SAFE_HP_ID)).isPresent();
            assertThat(feedbackSignalRepository.findById(SAFE_HP_ID).orElseThrow().getSuccessfulHandoverCount()).isEqualTo(1);
        });

        UUID partnerId = UUID.randomUUID();
        String token = mintToken(partnerId, "partner@locator.test", "DELIVERY_PARTNER");

        mockMvc.perform(get("/api/v1/handover/recommendations/{deliveryId}", DELIVERY_ID)
                        .param("riderLatitude", "12.9715")
                        .param("riderLongitude", "77.5945")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendedHandoverPointId").value(SAFE_HP_ID.toString()))
                .andExpect(jsonPath("$.customerPreferenceOverridden").value(true))
                .andExpect(jsonPath("$.candidates.length()").value(1))
                .andExpect(jsonPath("$.excludedCandidates.length()").value(1));

        // Selecting the restricted point is rejected cleanly
        mockMvc.perform(post("/api/v1/handover/select")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "deliveryId", DELIVERY_ID.toString(),
                                "handoverPointId", RESTRICTED_HP_ID.toString(),
                                "overrideCustomerPreference", false
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("HANDOVER_POINT_RESTRICTED"));

        mockMvc.perform(post("/api/v1/handover/select")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "deliveryId", DELIVERY_ID.toString(),
                                "destinationId", DEST_ID.toString(),
                                "handoverPointId", SAFE_HP_ID.toString(),
                                "overrideCustomerPreference", true,
                                "reason", "Customer preferred side gate is closed"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.handoverPointId").value(SAFE_HP_ID.toString()));

        JsonNode recEvent = pollKafkaEvent("locator.handover.recommended.v1", "HandoverPointRecommended", SAFE_HP_ID.toString());
        assertThat(recEvent.get("payload").get("customerPreferenceOverridden").asBoolean()).isTrue();

        JsonNode selEvent = pollKafkaEvent("locator.handover.selected.v1", "HandoverPointSelected", SAFE_HP_ID.toString());
        assertThat(selEvent.get("payload").get("deliveryId").asText()).isEqualTo(DELIVERY_ID.toString());
    }

    private JsonNode pollKafkaEvent(String topic, String expectedType, String expectedPointId) throws Exception {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "handover-it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
        );
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(topic));
            Instant deadline = Instant.now().plusSeconds(15);
            while (Instant.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(300))) {
                    JsonNode env = objectMapper.readTree(record.value());
                    if (expectedType.equals(env.path("eventType").asText())) {
                        JsonNode p = env.path("payload");
                        String id = p.has("recommendedHandoverPointId")
                                ? p.get("recommendedHandoverPointId").asText()
                                : p.path("handoverPointId").asText();
                        if (expectedPointId.equals(id)) {
                            return env;
                        }
                    }
                }
            }
        }
        throw new AssertionError("Timed out waiting for event " + expectedType);
    }

    private String mintToken(UUID userId, String email, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer("locator-identity")
                .subject(userId.toString())
                .claim("email", email)
                .claim("role", role)
                .claim("token_type", "access")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(RSA_KEY_PAIR.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String toPublicPem(KeyPair keyPair) {
        String encoded = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(keyPair.getPublic().getEncoded());
        return "-----BEGIN PUBLIC KEY-----\n" + encoded + "\n-----END PUBLIC KEY-----";
    }
}
