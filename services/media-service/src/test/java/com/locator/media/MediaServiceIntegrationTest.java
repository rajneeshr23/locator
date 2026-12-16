package com.locator.media;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.media.grpc.MediaGrpcServerLifecycle;
import com.locator.media.repository.OutboxEventRepository;
import com.locator.media.repository.ReferenceImageRepository;
import com.locator.proto.media.v1.GetMediaRequest;
import com.locator.proto.media.v1.MediaDownloadDto;
import com.locator.proto.media.v1.MediaQueryServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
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
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MediaServiceIntegrationTest {

    private static final String MINIO_IMAGE =
            "cgr.dev/chainguard/minio@sha256:f0c756e741c11dc1f85618403c28c39915cd5618ce41437aac80dfdfc4579d6d";
    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("locator_media")
            .withUsername("media_user")
            .withPassword("media_test_pw");

    @Container
    static final GenericContainer<?> MINIO = new GenericContainer<>(MINIO_IMAGE)
            .withEnv("MINIO_ROOT_USER", "minioadmin")
            .withEnv("MINIO_ROOT_PASSWORD", "minioadmin123")
            .withCommand("server", "/data")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000).forStatusCode(200));

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.1");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        String minioUrl = "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000);
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("locator.storage.endpoint", () -> minioUrl);
        registry.add("locator.storage.public-endpoint", () -> minioUrl);
        registry.add("locator.storage.access-key", () -> "minioadmin");
        registry.add("locator.storage.secret-key", () -> "minioadmin123");
        registry.add("locator.storage.bucket", () -> "locator-media-test");
        registry.add("locator.security.jwt.public-key-pem", () -> toPublicPem(RSA_KEY_PAIR));
        registry.add("locator.grpc.port", () -> "0");
        registry.add("locator.outbox.poll-interval-ms", () -> "200");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ReferenceImageRepository referenceImageRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private MediaGrpcServerLifecycle grpcLifecycle;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void cleanDatabase() {
        outboxEventRepository.deleteAll();
        referenceImageRepository.deleteAll();
    }

    @Test
    void endToEndUploadConfirmThumbnailSignedUrlsGrpcAndKafkaOutbox() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID destinationId = UUID.randomUUID();
        UUID entranceId = UUID.randomUUID();
        String customerToken = mintToken(customerId, "customer@locator.test", "CUSTOMER");

        byte[] pngBytes = createSamplePng(640, 320);
        String uploadRequestBody = objectMapper.writeValueAsString(Map.of(
                "category", "ENTRANCE",
                "destinationId", destinationId.toString(),
                "entranceId", entranceId.toString(),
                "contentType", "image/png",
                "fileSizeBytes", pngBytes.length,
                "description", "North security gatehouse"
        ));

        MvcResult uploadUrlResult = mockMvc.perform(post("/api/v1/media/upload-url")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(uploadRequestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mediaId").isNotEmpty())
                .andExpect(jsonPath("$.uploadUrl").isNotEmpty())
                .andReturn();

        JsonNode uploadJson = objectMapper.readTree(uploadUrlResult.getResponse().getContentAsString());
        String mediaId = uploadJson.get("mediaId").asText();
        String uploadUrl = uploadJson.get("uploadUrl").asText();

        HttpResponse<Void> minioPutResponse = httpClient.send(
                HttpRequest.newBuilder(URI.create(uploadUrl))
                        .header("Content-Type", "image/png")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(pngBytes))
                        .build(),
                HttpResponse.BodyHandlers.discarding()
        );
        assertThat(minioPutResponse.statusCode()).isBetween(200, 299);

        mockMvc.perform(post("/api/v1/media/{mediaId}/confirm", mediaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.thumbnailStorageKey").value("thumbnails/" + mediaId + ".png"))
                .andExpect(jsonPath("$.sha256Checksum").isNotEmpty())
                .andExpect(jsonPath("$.downloadUrl").isNotEmpty())
                .andExpect(jsonPath("$.thumbnailUrl").isNotEmpty());

        MvcResult signedUrlResult = mockMvc.perform(get("/api/v1/media/{mediaId}/url", mediaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.downloadUrl").isNotEmpty())
                .andExpect(jsonPath("$.thumbnailUrl").isNotEmpty())
                .andReturn();

        JsonNode signedJson = objectMapper.readTree(signedUrlResult.getResponse().getContentAsString());
        HttpResponse<byte[]> thumbFetch = httpClient.send(
                HttpRequest.newBuilder(URI.create(signedJson.get("thumbnailUrl").asText())).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray()
        );
        assertThat(thumbFetch.statusCode()).isEqualTo(200);
        BufferedImage thumbImage = ImageIO.read(new ByteArrayInputStream(thumbFetch.body()));
        assertThat(thumbImage.getWidth()).isEqualTo(320);
        assertThat(thumbImage.getHeight()).isEqualTo(160);

        mockMvc.perform(get("/api/v1/media/by-destination/{destinationId}", destinationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(mediaId));

        ManagedChannel channel = ManagedChannelBuilder.forAddress("127.0.0.1", grpcLifecycle.getPort())
                .usePlaintext()
                .build();
        try {
            MediaDownloadDto grpcResponse = MediaQueryServiceGrpc.newBlockingStub(channel)
                    .getMediaDownloadUrl(GetMediaRequest.newBuilder()
                            .setMediaId(mediaId)
                            .setRequesterId(customerId.toString())
                            .build());
            assertThat(grpcResponse.getMediaId()).isEqualTo(mediaId);
            assertThat(grpcResponse.getContentType()).isEqualTo("image/png");
            assertThat(grpcResponse.getSignedDownloadUrl()).contains("http://");
        } finally {
            channel.shutdownNow();
        }

        JsonNode eventEnvelope = pollKafkaEvent("locator.media.reference-uploaded.v1", mediaId);
        assertThat(eventEnvelope.get("eventType").asText()).isEqualTo("ReferenceImageUploaded");
        assertThat(eventEnvelope.get("eventVersion").asInt()).isEqualTo(1);
        assertThat(eventEnvelope.get("payload").get("imageId").asText()).isEqualTo(mediaId);
        assertThat(eventEnvelope.get("payload").get("destinationId").asText()).isEqualTo(destinationId.toString());
        assertThat(eventEnvelope.get("payload").get("entranceId").asText()).isEqualTo(entranceId.toString());

        mockMvc.perform(delete("/api/v1/media/{mediaId}", mediaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/media/{mediaId}", mediaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsSpoofedContentOnConfirmAndRequiresJwt() throws Exception {
        mockMvc.perform(post("/api/v1/media/upload-url")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        UUID customerId = UUID.randomUUID();
        String customerToken = mintToken(customerId, "customer@locator.test", "CUSTOMER");
        byte[] fakeBytes = "NOT_A_REAL_JPEG".getBytes(StandardCharsets.UTF_8);

        MvcResult uploadUrlResult = mockMvc.perform(post("/api/v1/media/upload-url")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "category", "LANDMARK",
                                "contentType", "image/jpeg",
                                "fileSizeBytes", fakeBytes.length
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode uploadJson = objectMapper.readTree(uploadUrlResult.getResponse().getContentAsString());
        String mediaId = uploadJson.get("mediaId").asText();

        httpClient.send(
                HttpRequest.newBuilder(URI.create(uploadJson.get("uploadUrl").asText()))
                        .header("Content-Type", "image/jpeg")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(fakeBytes))
                        .build(),
                HttpResponse.BodyHandlers.discarding()
        );

        mockMvc.perform(post("/api/v1/media/{mediaId}/confirm", mediaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MEDIA_MAGIC_MISMATCH"));
    }

    private JsonNode pollKafkaEvent(String topic, String expectedImageId) throws Exception {
        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "media-it-" + UUID.randomUUID(),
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
                    if (expectedImageId.equals(envelope.path("payload").path("imageId").asText())) {
                        return envelope;
                    }
                }
            }
        }
        throw new AssertionError("Timed out waiting for ReferenceImageUploaded event for mediaId " + expectedImageId);
    }

    private byte[] createSamplePng(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(22, 163, 74));
        g.fillRect(0, 0, width, height);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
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
