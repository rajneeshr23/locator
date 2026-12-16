package com.locator.navigation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.navigation.repository.NavigationRouteRepository;
import com.locator.navigation.repository.OutboxEventRepository;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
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
import org.springframework.test.web.servlet.MvcResult;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class NavigationServiceIntegrationTest {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();
    private static final UUID DEST_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID BUILDING_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID ENTRANCE_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID HANDOVER_ID = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    private static HttpServer upstreamStubServer;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("locator_navigation")
            .withUsername("navigation_user")
            .withPassword("navigation_test_pw");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4.2-alpine")
            .withExposedPorts(6379)
            .waitingFor(Wait.forListeningPort());

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.1");

    @BeforeAll
    static void startUpstreamStubs() throws Exception {
        upstreamStubServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstreamStubServer.createContext("/api/v1/destinations/", exchange -> {
            String body = """
                    {
                      "id": "%s",
                      "buildingId": "%s",
                      "buildingName": "Emerald Court",
                      "tower": "Tower B",
                      "floor": "3",
                      "flatNumber": "301",
                      "landmarkNotes": "Behind bakery",
                      "coordinate": {"latitude": 12.9716, "longitude": 77.5946, "accuracyMeters": 5.0},
                      "preferredEntranceId": "%s",
                      "preferredHandoverPointId": "%s"
                    }
                    """.formatted(DEST_ID, BUILDING_ID, ENTRANCE_ID, HANDOVER_ID);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        upstreamStubServer.createContext("/api/v1/geospatial/buildings/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String body;
            if (path.endsWith("/entrances")) {
                body = """
                        [{"id":"%s","buildingId":"%s","name":"North Gate 2","coordinate":{"latitude":12.9718,"longitude":77.5949},"verificationStatus":"VERIFIED"}]
                        """.formatted(ENTRANCE_ID, BUILDING_ID);
            } else if (path.endsWith("/handover-points")) {
                body = """
                        [{"id":"%s","buildingId":"%s","name":"Security Desk","coordinate":{"latitude":12.9719,"longitude":77.5950},"navigationInstructions":"Leave parcel with desk guard","verificationStatus":"VERIFIED"}]
                        """.formatted(HANDOVER_ID, BUILDING_ID);
            } else {
                body = """
                        [{"id":"eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee","instructions":"Pass North Gate 2 barrier and take first left path"}]
                        """;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        upstreamStubServer.start();
    }

    @AfterAll
    static void stopUpstreamStubs() {
        if (upstreamStubServer != null) {
            upstreamStubServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        String stubBaseUrl = "http://127.0.0.1:" + upstreamStubServer.getAddress().getPort();
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("locator.navigation.destination-service-url", () -> stubBaseUrl);
        registry.add("locator.navigation.geospatial-service-url", () -> stubBaseUrl);
        registry.add("locator.security.jwt.public-key-pem", () -> toPublicPem(RSA_KEY_PAIR));
        registry.add("locator.outbox.poll-interval-ms", () -> "200");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NavigationRouteRepository routeRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @BeforeEach
    void cleanDb() {
        outboxEventRepository.deleteAll();
        routeRepository.deleteAll();
    }

    @Test
    void generatesCachesRecalculatesRouteAndPublishesRouteGeneratedEvents() throws Exception {
        mockMvc.perform(post("/api/v1/navigation/routes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        UUID partnerId = UUID.randomUUID();
        UUID deliveryId = UUID.randomUUID();
        String token = mintToken(partnerId, "partner@locator.test", "DELIVERY_PARTNER");

        String routeBody = objectMapper.writeValueAsString(Map.of(
                "deliveryId", deliveryId.toString(),
                "origin", Map.of("latitude", 12.9680, "longitude", 77.5900, "accuracyMeters", 5.0),
                "destinationId", DEST_ID.toString(),
                "profile", "TWO_WHEELER",
                "includeAlternatives", true
        ));

        MvcResult created = mockMvc.perform(post("/api/v1/navigation/routes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(routeBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deliveryId").value(deliveryId.toString()))
                .andExpect(jsonPath("$.provider").value("mock"))
                .andExpect(jsonPath("$.targetEntranceId").value(ENTRANCE_ID.toString()))
                .andExpect(jsonPath("$.targetHandoverPointId").value(HANDOVER_ID.toString()))
                .andExpect(jsonPath("$.alternatives.length()").value(1))
                .andExpect(jsonPath("$.lastFiftyMetersGuidance.entranceName").value("North Gate 2"))
                .andExpect(jsonPath("$.lastFiftyMetersGuidance.handoverPointName").value("Security Desk"))
                .andReturn();

        String routeId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/v1/navigation/deliveries/{deliveryId}/active-route", deliveryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(routeId))
                .andExpect(jsonPath("$.active").value(true));

        String recalcBody = objectMapper.writeValueAsString(Map.of(
                "currentLocation", Map.of("latitude", 12.9700, "longitude", 77.5920, "accuracyMeters", 5.0),
                "reason", "Off-route deviation",
                "includeAlternatives", false
        ));

        MvcResult recalculated = mockMvc.perform(post("/api/v1/navigation/routes/{routeId}/recalculate", routeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(recalcBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recalculatedFromRouteId").value(routeId))
                .andExpect(jsonPath("$.recalculationReason").value("Off-route deviation"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        String newRouteId = objectMapper.readTree(recalculated.getResponse().getContentAsString()).get("id").asText();
        assertThat(routeRepository.findById(UUID.fromString(routeId)).orElseThrow().isActive()).isFalse();

        JsonNode event = pollKafkaEvent("locator.navigation.route-generated.v1", newRouteId);
        assertThat(event.get("eventType").asText()).isEqualTo("RouteGenerated");
        assertThat(event.get("eventVersion").asInt()).isEqualTo(1);
        assertThat(event.get("payload").get("deliveryId").asText()).isEqualTo(deliveryId.toString());
        assertThat(event.get("payload").get("provider").asText()).isEqualTo("mock");
    }

    private JsonNode pollKafkaEvent(String topic, String expectedRouteId) throws Exception {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "nav-it-" + UUID.randomUUID(),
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
                    if (expectedRouteId.equals(envelope.path("payload").path("routeId").asText())) {
                        return envelope;
                    }
                }
            }
        }
        throw new AssertionError("Timed out waiting for RouteGenerated event for routeId " + expectedRouteId);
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
