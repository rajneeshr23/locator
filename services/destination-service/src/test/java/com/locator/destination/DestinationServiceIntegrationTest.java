package com.locator.destination;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.destination.repository.DestinationRepository;
import com.locator.destination.repository.OutboxEventRepository;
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
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class DestinationServiceIntegrationTest {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("locator_destination")
            .withUsername("destination_user")
            .withPassword("destination_test_pw");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.1");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("locator.security.jwt.public-key-pem", () -> toPublicPem(RSA_KEY_PAIR));
        registry.add("locator.outbox.poll-interval-ms", () -> "200");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DestinationRepository destinationRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @BeforeEach
    void cleanDb() {
        outboxEventRepository.deleteAll();
        destinationRepository.deleteAll();
    }

    @Test
    void createsUpdatesSelectsEntranceAndPublishesOutboxEventsToKafka() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID otherCustomerId = UUID.randomUUID();
        UUID riderId = UUID.randomUUID();
        UUID entranceId = UUID.randomUUID();
        UUID handoverId = UUID.randomUUID();

        String customerToken = signToken(customerId, "cust@locator.local", "CUSTOMER");
        String otherToken = signToken(otherCustomerId, "other@locator.local", "CUSTOMER");
        String riderToken = signToken(riderId, "rider@locator.local", "DELIVERY_PARTNER");

        String createJson = """
                {
                  "name": "Home",
                  "address": "42 Indiranagar, Bengaluru",
                  "buildingName": "Green Residency",
                  "tower": "B",
                  "floor": "4",
                  "flatNumber": "B-402",
                  "landmarkNotes": "Blue Gate 2 signboard",
                  "coordinate": { "latitude": 12.9716, "longitude": 77.5946, "accuracyMeters": 5.0 },
                  "preferredHandoverPointId": "%s"
                }
                """.formatted(handoverId);

        MvcResult createResult = mockMvc.perform(post("/api/v1/destinations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("UNVERIFIED"))
                .andExpect(jsonPath("$.buildingName").value("Green Residency"))
                .andReturn();

        String destId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText();

        // Owner & Delivery Partner can read; another customer is forbidden
        mockMvc.perform(get("/api/v1/destinations/{id}", destId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredHandoverPointId").value(handoverId.toString()));

        mockMvc.perform(get("/api/v1/destinations/{id}", destId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isForbidden());

        // Select entrance
        mockMvc.perform(post("/api/v1/destinations/{id}/entrances", destId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entranceId\":\"" + entranceId + "\",\"instructions\":\"Use Gate 2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredEntranceId").value(entranceId.toString()));

        // Update destination
        String updateJson = """
                {
                  "name": "Home Updated",
                  "address": "42 Indiranagar, Bengaluru",
                  "buildingName": "Green Residency",
                  "tower": "B",
                  "floor": "4",
                  "flatNumber": "B-402",
                  "landmarkNotes": "Use Gate 2",
                  "coordinate": { "latitude": 12.9717, "longitude": 77.5947, "accuracyMeters": 4.0 },
                  "preferredEntranceId": "%s",
                  "preferredHandoverPointId": "%s"
                }
                """.formatted(entranceId, handoverId);

        mockMvc.perform(put("/api/v1/destinations/{id}", destId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Home Updated"));

        // Verify handover-points ref endpoint
        mockMvc.perform(get("/api/v1/destinations/{id}/handover-points", destId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].handoverPointId").value(handoverId.toString()));

        // Verify real Kafka outbox delivery for DestinationCreated and EntranceSelected
        List<ConsumerRecord<String, String>> records = consumeMessages(
                List.of("locator.destination.created.v1", "locator.destination.entrance-selected.v1"), 2);
        assertThat(records).hasSizeGreaterThanOrEqualTo(2);

        JsonNode createdEnvelope = objectMapper.readTree(
                records.stream().filter(r -> r.topic().equals("locator.destination.created.v1")).findFirst().orElseThrow().value());
        assertThat(createdEnvelope.get("eventType").asText()).isEqualTo("DestinationCreated");
        assertThat(createdEnvelope.get("payload").get("destinationId").asText()).isEqualTo(destId);

        // Verify outbox rows transitioned to PUBLISHED
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline
                && outboxEventRepository.findAll().stream().anyMatch(e -> !"PUBLISHED".equals(e.getStatus()))) {
            Thread.sleep(100);
        }
        assertThat(outboxEventRepository.findAll()).allMatch(e -> "PUBLISHED".equals(e.getStatus()));

        // Health & OpenAPI check
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    private List<ConsumerRecord<String, String>> consumeMessages(List<String> topics, int minCount) {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dest-it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
        );
        List<ConsumerRecord<String, String>> collected = new ArrayList<>();
        try (var consumer = new KafkaConsumer<String, String>(props)) {
            consumer.subscribe(topics);
            long deadline = System.currentTimeMillis() + 15_000;
            while (collected.size() < minCount && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(300)).forEach(collected::add);
            }
        }
        return collected;
    }

    private static String signToken(UUID userId, String email, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId.toString())
                .issuer("locator-identity")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("email", email)
                .claim("role", role)
                .claim("token_type", "access")
                .signWith(RSA_KEY_PAIR.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            return gen.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String toPublicPem(KeyPair keyPair) {
        return "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keyPair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
    }
}
