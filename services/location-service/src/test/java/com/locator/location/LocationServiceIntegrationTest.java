package com.locator.location;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.location.domain.entity.LocationSampleEntity;
import com.locator.location.domain.model.EstimationMode;
import com.locator.location.domain.model.LocationSource;
import com.locator.location.repository.LocationSampleRepository;
import com.locator.location.repository.OutboxEventRepository;
import com.locator.location.service.LocationSampleRetentionService;
import io.jsonwebtoken.Jwts;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class LocationServiceIntegrationTest {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("locator_location")
            .withUsername("location_user")
            .withPassword("location_test_pw");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4.2-alpine")
            .withExposedPorts(6379)
            .waitingFor(Wait.forListeningPort());

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.1");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("locator.security.jwt.public-key-pem", () -> toPublicPem(RSA_KEY_PAIR));
        registry.add("locator.outbox.poll-interval-ms", () -> "200");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LocationSampleRepository locationSampleRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private LocationSampleRetentionService retentionService;

    @BeforeEach
    void cleanDb() {
        outboxEventRepository.deleteAll();
        locationSampleRepository.deleteAll();
    }

    @Test
    void ingestsBatchUpdatesRedisSamplesPostgresAndPublishesKafkaOutbox() throws Exception {
        mockMvc.perform(post("/api/v1/locations/updates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        UUID partnerId = UUID.randomUUID();
        UUID deliveryId = UUID.randomUUID();
        String partnerToken = mintToken(partnerId, "partner@locator.test", "DELIVERY_PARTNER");

        Instant t0 = Instant.now().minusSeconds(12);
        Instant t1 = Instant.now().minusSeconds(9);
        Instant t2 = Instant.now().minusSeconds(6);

        // 3 rapid close ticks: only the initial tick should be sampled in PostgreSQL, while Redis keeps latest.
        String batchBody = objectMapper.writeValueAsString(Map.of(
                "deliveryId", deliveryId.toString(),
                "observations", List.of(
                        Map.of(
                                "coordinate", Map.of("latitude", 12.97160, "longitude", 77.59460, "accuracyMeters", 6.0),
                                "speedMps", 1.8,
                                "bearingDegrees", 90.0,
                                "source", "FUSED",
                                "recordedAt", t0.toString()
                        ),
                        Map.of(
                                "coordinate", Map.of("latitude", 12.97161, "longitude", 77.59462, "accuracyMeters", 6.0),
                                "speedMps", 1.8,
                                "bearingDegrees", 90.0,
                                "source", "FUSED",
                                "recordedAt", t1.toString()
                        ),
                        Map.of(
                                "coordinate", Map.of("latitude", 12.97162, "longitude", 77.59464, "accuracyMeters", 7.0),
                                "speedMps", 1.8,
                                "bearingDegrees", 90.0,
                                "source", "FUSED",
                                "recordedAt", t2.toString()
                        )
                )
        ));

        mockMvc.perform(post("/api/v1/locations/updates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchBody))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.deliveryId").value(deliveryId.toString()))
                .andExpect(jsonPath("$.deliveryPartnerId").value(partnerId.toString()))
                .andExpect(jsonPath("$.estimationMode").value("GPS_FILTERED"))
                .andExpect(jsonPath("$.sampledToHistory").value(true));

        assertThat(locationSampleRepository.findTop50ByDeliveryIdOrderByRecordedAtDesc(deliveryId)).hasSize(1);

        mockMvc.perform(get("/api/v1/locations/partners/{partnerId}/latest", partnerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryId").value(deliveryId.toString()))
                .andExpect(jsonPath("$.rawCoordinate.latitude").value(12.97162));

        mockMvc.perform(get("/api/v1/locations/deliveries/{deliveryId}/live", deliveryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryPartnerId").value(partnerId.toString()))
                .andExpect(jsonPath("$.estimationMode").value("GPS_FILTERED"));

        mockMvc.perform(get("/api/v1/locations/deliveries/{deliveryId}/history", deliveryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        JsonNode event = pollKafkaEvent("locator.location.partner-updated.v1", deliveryId.toString());
        assertThat(event.get("eventType").asText()).isEqualTo("DeliveryPartnerLocationUpdated");
        assertThat(event.get("eventVersion").asInt()).isEqualTo(1);
        assertThat(event.get("payload").get("deliveryId").asText()).isEqualTo(deliveryId.toString());
        assertThat(event.get("payload").get("deliveryPartnerId").asText()).isEqualTo(partnerId.toString());

        // Customer role cannot submit partner location updates (403)
        String customerToken = mintToken(UUID.randomUUID(), "cust@locator.test", "CUSTOMER");
        mockMvc.perform(post("/api/v1/locations/updates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchBody))
                .andExpect(status().isForbidden());

        // Retention purge deletes samples > 30 days old while preserving recent samples
        UUID expiredSampleId = UUID.randomUUID();
        locationSampleRepository.save(new LocationSampleEntity(
                expiredSampleId,
                deliveryId,
                partnerId,
                12.9710,
                77.5940,
                12.9710,
                77.5940,
                10.0,
                2.0,
                45.0,
                0.9,
                LocationSource.FUSED,
                EstimationMode.GPS_FILTERED,
                Instant.now().minus(Duration.ofDays(35))
        ));
        assertThat(locationSampleRepository.findById(expiredSampleId)).isPresent();
        int purged = retentionService.purgeExpiredSamplesNow();
        assertThat(purged).isEqualTo(1);
        assertThat(locationSampleRepository.findById(expiredSampleId)).isEmpty();
        assertThat(locationSampleRepository.findTop50ByDeliveryIdOrderByRecordedAtDesc(deliveryId)).hasSize(1);
    }

    private JsonNode pollKafkaEvent(String topic, String expectedDeliveryId) throws Exception {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "location-it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
        );
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(topic));
            Instant deadline = Instant.now().plusSeconds(15);
            while (Instant.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(300))) {
                    JsonNode envelope = objectMapper.readTree(record.value());
                    if (expectedDeliveryId.equals(envelope.path("payload").path("deliveryId").asText())) {
                        return envelope;
                    }
                }
            }
        }
        throw new AssertionError("Timed out waiting for DeliveryPartnerLocationUpdated event for deliveryId " + expectedDeliveryId);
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
