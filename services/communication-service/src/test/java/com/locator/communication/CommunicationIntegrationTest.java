package com.locator.communication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.communication.dto.MessageResponse;
import com.locator.communication.dto.MessageStatusEventDto;
import com.locator.communication.repository.OutboxEventRepository;
import com.locator.proto.translation.v1.TranslateTextRequest;
import com.locator.proto.translation.v1.TranslateTextResponse;
import com.locator.proto.translation.v1.TranslationServiceGrpc;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.stub.StreamObserver;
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
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import java.lang.reflect.Type;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class CommunicationIntegrationTest {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();
    private static final UUID DELIVERY_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID CUSTOMER_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID PARTNER_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    private static Server grpcTranslationServer;
    private static volatile boolean failTranslationGrpc = false;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("locator_communication")
            .withUsername("communication_user")
            .withPassword("communication_test_pw");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.1");

    @LocalServerPort
    private int serverPort;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @BeforeAll
    static void startGrpcTranslationStub() throws Exception {
        grpcTranslationServer = ServerBuilder.forPort(0)
                .addService(new TranslationServiceGrpc.TranslationServiceImplBase() {
                    @Override
                    public void translateText(
                            TranslateTextRequest request,
                            StreamObserver<TranslateTextResponse> responseObserver
                    ) {
                        if (failTranslationGrpc) {
                            responseObserver.onError(io.grpc.Status.UNAVAILABLE
                                    .withDescription("Simulated translation outage")
                                    .asRuntimeException());
                            return;
                        }
                        responseObserver.onNext(TranslateTextResponse.newBuilder()
                                .setOriginalText(request.getText())
                                .setTranslatedText("[HI] " + request.getText())
                                .setDetectedSourceLanguage("en")
                                .setTargetLanguage(request.getTargetLanguage())
                                .setProvider("mock-grpc")
                                .addPreservedEntities("Gate 3")
                                .build());
                        responseObserver.onCompleted();
                    }
                })
                .build()
                .start();
    }

    @AfterAll
    static void stopGrpcTranslationStub() {
        if (grpcTranslationServer != null) {
            grpcTranslationServer.shutdownNow();
        }
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("locator.security.jwt.public-key-pem", () -> toPem(RSA_KEY_PAIR.getPublic().getEncoded()));
        registry.add("locator.communication.translation-grpc-enabled", () -> "true");
        registry.add("locator.communication.translation-grpc-target",
                () -> "127.0.0.1:" + grpcTranslationServer.getPort());
        registry.add("locator.communication.translation-service-url", () -> "http://127.0.0.1:1");
        registry.add("locator.outbox.poll-interval-ms", () -> "250");
    }

    @Test
    void healthAndEndToEndConversationWebSocketTranslationStatusFallbackAndKafkaOutbox() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // Unauthenticated REST request rejected
        mockMvc.perform(get("/api/v1/communications/conversations/by-delivery/" + DELIVERY_ID))
                .andExpect(status().isUnauthorized());

        String customerToken = createToken(CUSTOMER_ID, "CUSTOMER");
        String partnerToken = createToken(PARTNER_ID, "DELIVERY_PARTNER");

        // 1. Customer creates conversation
        String createPayload = objectMapper.writeValueAsString(Map.of(
                "deliveryId", DELIVERY_ID,
                "customerId", CUSTOMER_ID,
                "deliveryPartnerId", PARTNER_ID,
                "customerLanguage", "en",
                "partnerLanguage", "hi"
        ));
        String convResponse = mockMvc.perform(post("/api/v1/communications/conversations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deliveryId").value(DELIVERY_ID.toString()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID conversationId = UUID.fromString(objectMapper.readTree(convResponse).get("id").asText());

        // 2. Unauthenticated WebSocket connection fails handshake
        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter jacksonConverter = new MappingJackson2MessageConverter();
        jacksonConverter.setObjectMapper(objectMapper);
        stompClient.setMessageConverter(jacksonConverter);

        String wsUrl = "ws://127.0.0.1:" + serverPort + "/ws/communications";
        assertThatThrownBy(() -> stompClient.connectAsync(wsUrl, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS))
                .isInstanceOf(Exception.class);

        // 3. Authenticated partner subscribes via WebSocket STOMP
        WebSocketHttpHeaders wsHeaders = new WebSocketHttpHeaders();
        wsHeaders.add(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken);
        BlockingQueue<MessageResponse> wsMessages = new LinkedBlockingQueue<>();
        BlockingQueue<MessageStatusEventDto> wsStatuses = new LinkedBlockingQueue<>();

        StompSession session = stompClient.connectAsync(wsUrl, wsHeaders, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);
        session.subscribe("/topic/conversations/" + conversationId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return MessageResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                wsMessages.offer((MessageResponse) payload);
            }
        });
        session.subscribe("/topic/conversations/" + conversationId + "/status", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return MessageStatusEventDto.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                wsStatuses.offer((MessageStatusEventDto) payload);
            }
        });

        try {
            // 4. Customer sends message (translated via gRPC TranslationService)
            String msgBody = objectMapper.writeValueAsString(Map.of(
                    "originalText", "Please meet at Gate 3",
                    "preserveEntities", List.of("Gate 3"),
                    "clientMessageId", "msg-it-1"
            ));
            String msgJson = mockMvc.perform(post("/api/v1/communications/conversations/" + conversationId + "/messages")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(msgBody))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.originalText").value("Please meet at Gate 3"))
                    .andExpect(jsonPath("$.translatedText").value("[HI] Please meet at Gate 3"))
                    .andExpect(jsonPath("$.translationStatus").value("TRANSLATED"))
                    .andExpect(jsonPath("$.deliveryStatus").value("SENT"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            UUID messageId = UUID.fromString(objectMapper.readTree(msgJson).get("id").asText());

            // Real-time WebSocket message pushed to partner
            MessageResponse wsPushed = wsMessages.poll(5, TimeUnit.SECONDS);
            assertThat(wsPushed).isNotNull();
            assertThat(wsPushed.id()).isEqualTo(messageId);
            assertThat(wsPushed.translatedText()).isEqualTo("[HI] Please meet at Gate 3");

            // 5. Partner updates status to READ -> real-time WebSocket status event
            mockMvc.perform(post("/api/v1/communications/messages/" + messageId + "/status")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"READ\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.deliveryStatus").value("READ"));

            MessageStatusEventDto statusEvent = wsStatuses.poll(5, TimeUnit.SECONDS);
            assertThat(statusEvent).isNotNull();
            assertThat(statusEvent.deliveryStatus()).isEqualTo("READ");

            // 6. Simulate translation service outage -> FALLBACK_ORIGINAL_ONLY
            failTranslationGrpc = true;
            mockMvc.perform(post("/api/v1/communications/conversations/" + conversationId + "/messages")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"originalText\":\"Waiting at Gate 3\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.translationStatus").value("FALLBACK_ORIGINAL_ONLY"))
                    .andExpect(jsonPath("$.originalText").value("Waiting at Gate 3"))
                    .andExpect(jsonPath("$.deliveryStatus").value("SENT"));
            failTranslationGrpc = false;

            // 7. Paginated history contains both messages
            mockMvc.perform(get("/api/v1/communications/conversations/" + conversationId + "/messages")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + partnerToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(2));

            // 8. Verify Kafka outbox relay publishes CommunicationMessageSent
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                assertThat(outboxEventRepository.findAll())
                        .allSatisfy(evt -> assertThat(evt.getStatus()).isEqualTo("PUBLISHED"));
            });

            try (KafkaConsumer<String, String> consumer = createKafkaConsumer()) {
                consumer.subscribe(List.of("locator.communication.message-sent.v1"));
                ConsumerRecord<String, String> rec = pollForRecord(consumer);
                assertThat(rec).isNotNull();
                JsonNode envelope = objectMapper.readTree(rec.value());
                assertThat(envelope.get("eventType").asText()).isEqualTo("CommunicationMessageSent");
            }
        } finally {
            session.disconnect();
            stompClient.stop();
        }
    }

    private static KafkaConsumer<String, String> createKafkaConsumer() {
        return new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "comm-it-" + UUID.randomUUID(),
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
