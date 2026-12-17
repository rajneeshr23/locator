package com.locator.feedback;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.feedback.repository.OutboxEventRepository;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class FeedbackIntegrationTest {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();
    private static final UUID ENTRANCE_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID BUILDING_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final AtomicInteger GEOSPATIAL_SYNC_CALLS = new AtomicInteger(0);
    private static HttpServer geospatialStubServer;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("locator_feedback")
            .withUsername("feedback_user")
            .withPassword("feedback_test_pw");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.1");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @BeforeAll
    static void startGeospatialStub() throws Exception {
        geospatialStubServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        geospatialStubServer.createContext("/api/v1/geospatial/verifications", exchange -> {
            GEOSPATIAL_SYNC_CALLS.incrementAndGet();
            byte[] ok = "{\"status\":\"VERIFIED\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, ok.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(ok);
            }
        });
        geospatialStubServer.start();
    }

    @AfterAll
    static void stopGeospatialStub() {
        if (geospatialStubServer != null) {
            geospatialStubServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("locator.security.jwt.public-key-pem", () -> toPem(RSA_KEY_PAIR.getPublic().getEncoded()));
        registry.add("locator.feedback.geospatial-service-url",
                () -> "http://127.0.0.1:" + geospatialStubServer.getAddress().getPort());
        registry.add("locator.feedback.review-eligibility-threshold", () -> "2");
        registry.add("locator.outbox.poll-interval-ms", () -> "250");
    }

    @Test
    void endToEndFeedbackModerationReviewEligibilityAuditTrailGeospatialSyncAndKafkaOutbox() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        UUID partner1Id = UUID.randomUUID();
        UUID partner2Id = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        String partner1Token = createToken(partner1Id, "DELIVERY_PARTNER");
        String partner2Token = createToken(partner2Id, "CUSTOMER");
        String adminToken = createToken(adminId, "ADMIN");

        // Non-admin denied access to admin queue
        mockMvc.perform(get("/api/v1/feedback/admin/queue")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partner1Token))
                .andExpect(status().isForbidden());

        // 1. Partner 1 submits INCORRECT_ENTRANCE with correction proposal
        String firstReportBody = objectMapper.writeValueAsString(Map.of(
                "targetLocationId", ENTRANCE_ID,
                "targetEntityType", "ENTRANCE",
                "buildingId", BUILDING_ID,
                "entranceId", ENTRANCE_ID,
                "reportCategory", "INCORRECT_ENTRANCE",
                "description", "North Gate locked after 8pm; delivery goes via East Gate",
                "correctionProposal", Map.of(
                        "currentLatitude", 12.9710,
                        "currentLongitude", 77.5940,
                        "currentAccessNotes", "North Gate",
                        "proposedLatitude", 12.9718,
                        "proposedLongitude", 77.5951,
                        "proposedAccessNotes", "East Pedestrian Gate"
                )
        ));
        String firstResp = mockMvc.perform(post("/api/v1/feedback/reports")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partner1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstReportBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reviewStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.targetEligibilityStatus").value("UNDER_THRESHOLD"))
                .andExpect(jsonPath("$.corroboratingReporterCount").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID report1Id = UUID.fromString(objectMapper.readTree(firstResp).get("id").asText());

        // 2. Same reporter submits again -> count stays 1 (anti-spam)
        mockMvc.perform(post("/api/v1/feedback/location-report")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partner1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstReportBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.corroboratingReporterCount").value(1))
                .andExpect(jsonPath("$.targetEligibilityStatus").value("UNDER_THRESHOLD"));

        // 3. Distinct reporter 2 corroborates -> ELIGIBLE_FOR_REVIEW
        String secondBody = objectMapper.writeValueAsString(Map.of(
                "entranceId", ENTRANCE_ID,
                "reportCategory", "INACCESSIBLE_PATH",
                "description", "Path to North Gate blocked by construction"
        ));
        mockMvc.perform(post("/api/v1/feedback/reports")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partner2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.corroboratingReporterCount").value(2))
                .andExpect(jsonPath("$.targetEligibilityStatus").value("ELIGIBLE_FOR_REVIEW"));

        // 4. Admin checks moderation queue filtered by eligibleOnly=true
        mockMvc.perform(get("/api/v1/feedback/admin/queue")
                        .param("eligibleOnly", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3));

        // 5. Admin verifies report 1 with correction proposal applied -> syncs geospatial-service
        String reviewBody = objectMapper.writeValueAsString(Map.of(
                "decision", "VERIFIED",
                "reviewReason", "Confirmed East Gate relocation from 2 independent reports",
                "applyCorrectionProposal", true
        ));
        mockMvc.perform(post("/api/v1/feedback/admin/reports/" + report1Id + "/review")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.proposalApplied").value(true))
                .andExpect(jsonPath("$.geospatialSyncStatus").value("APPLIED"));

        assertThat(GEOSPATIAL_SYNC_CALLS.get()).isGreaterThanOrEqualTo(1);

        // 6. Immutable audit trail records both submission & admin verification
        mockMvc.perform(get("/api/v1/feedback/admin/audit-history")
                        .param("reportId", report1Id.toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].newStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.items[0].actorRole").value("ADMIN"));

        // 7. Kafka outbox relay publishes events
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(outboxEventRepository.findAll())
                    .isNotEmpty()
                    .allSatisfy(evt -> assertThat(evt.getStatus()).isEqualTo("PUBLISHED"));
        });

        try (KafkaConsumer<String, String> consumer = createKafkaConsumer()) {
            consumer.subscribe(List.of("locator.feedback.location-correction-approved.v1"));
            ConsumerRecord<String, String> rec = pollForRecord(consumer);
            assertThat(rec).isNotNull();
            JsonNode envelope = objectMapper.readTree(rec.value());
            assertThat(envelope.get("eventType").asText()).isEqualTo("LocationCorrectionApproved");
        }
    }

    private static KafkaConsumer<String, String> createKafkaConsumer() {
        return new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "feedback-it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
        ));
    }

    private static ConsumerRecord<String, String> pollForRecord(KafkaConsumer<String, String> consumer) {
        long deadline = System.currentTimeMillis() + 10_000L;
        while (System.currentTimeMillis() < deadline) {
            var records = consumer.poll(Duration.ofMillis(400));
            if (!records.isEmpty()) {
                return records.iterator().next();
            }
        }
        return null;
    }

    private static String createToken(UUID userId, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId.toString())
                .issuer("locator-identity")
                .claim("email", role.toLowerCase() + "@locator.dev")
                .claim("role", role)
                .claim("token_type", "access")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(900)))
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

    private static String toPem(byte[] encoded) {
        return "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(encoded)
                + "\n-----END PUBLIC KEY-----";
    }
}
