package com.locator.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.delivery.client.DestinationClient;
import com.locator.delivery.dto.response.DestinationSummary;
import com.locator.delivery.repository.DeliveryRepository;
import com.locator.delivery.repository.OutboxEventRepository;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class DeliveryServiceIntegrationTest {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("locator_delivery")
            .withUsername("delivery_user")
            .withPassword("delivery_test_pw");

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
    private DeliveryRepository deliveryRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @MockitoBean
    private DestinationClient destinationClient;

    @BeforeEach
    void cleanDb() {
        outboxEventRepository.deleteAll();
        deliveryRepository.deleteAll();
    }

    @Test
    void assignsDeliveryPartnerRetrievesAssignmentCompletesHandoverAndPublishesKafkaEvents() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        UUID otherPartnerId = UUID.randomUUID();
        UUID destinationId = UUID.randomUUID();
        UUID handoverPointId = UUID.randomUUID();

        String customerToken = signToken(customerId, "cust@locator.local", "CUSTOMER");
        String partnerToken = signToken(partnerId, "rider@locator.local", "DELIVERY_PARTNER");
        String otherPartnerToken = signToken(otherPartnerId, "other@locator.local", "DELIVERY_PARTNER");

        when(destinationClient.getDestination(eq(destinationId), anyString()))
                .thenReturn(new DestinationSummary(destinationId, customerId, UUID.randomUUID(), handoverPointId));

        String createJson = """
                {
                  "customerId": "%s",
                  "deliveryPartnerId": "%s",
                  "destinationId": "%s"
                }
                """.formatted(customerId, partnerId, destinationId);

        MvcResult createdResult = mockMvc.perform(post("/api/v1/deliveries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.selectedHandoverPointId").value(handoverPointId.toString()))
                .andReturn();

        String deliveryId = objectMapper.readTree(createdResult.getResponse().getContentAsString()).get("id").asText();

        // Assigned delivery partner retrieves their assignment
        mockMvc.perform(get("/api/v1/deliveries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(deliveryId))
                .andExpect(jsonPath("$.items[0].destinationId").value(destinationId.toString()));

        // Unassigned delivery partner is forbidden from viewing this delivery
        mockMvc.perform(get("/api/v1/deliveries/{id}", deliveryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherPartnerToken))
                .andExpect(status().isForbidden());

        // Rider advances status -> EN_ROUTE -> ARRIVED_AT_ENTRANCE -> completes manually
        mockMvc.perform(patch("/api/v1/deliveries/{id}/status", deliveryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"EN_ROUTE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_ROUTE"));

        mockMvc.perform(post("/api/v1/deliveries/{id}/complete", deliveryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmedManually\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        // Verify Kafka outbox events arrived
        List<ConsumerRecord<String, String>> records = consumeMessages(
                List.of(
                        "locator.delivery.assigned.v1",
                        "locator.handover.selected.v1",
                        "locator.delivery.handover-completed.v1"
                ),
                3
        );
        assertThat(records).hasSizeGreaterThanOrEqualTo(3);

        JsonNode completedEnvelope = objectMapper.readTree(
                records.stream()
                        .filter(r -> r.topic().equals("locator.delivery.handover-completed.v1"))
                        .findFirst().orElseThrow().value());
        assertThat(completedEnvelope.get("eventType").asText()).isEqualTo("HandoverCompleted");
        assertThat(completedEnvelope.get("payload").get("deliveryId").asText()).isEqualTo(deliveryId);
        assertThat(completedEnvelope.get("payload").get("confirmedManually").asBoolean()).isTrue();

        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline
                && outboxEventRepository.findAll().stream().anyMatch(e -> !"PUBLISHED".equals(e.getStatus()))) {
            Thread.sleep(100);
        }
        assertThat(outboxEventRepository.findAll()).allMatch(e -> "PUBLISHED".equals(e.getStatus()));

        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    private List<ConsumerRecord<String, String>> consumeMessages(List<String> topics, int minCount) {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "delivery-it-" + UUID.randomUUID(),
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
