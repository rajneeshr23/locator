package com.locator.geospatial;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.geospatial.grpc.GrpcServerLifecycle;
import com.locator.proto.common.v1.Coordinate;
import com.locator.proto.geospatial.v1.GeospatialQueryServiceGrpc;
import com.locator.proto.geospatial.v1.GetBuildingRequest;
import com.locator.proto.geospatial.v1.NearbyQueryRequest;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.jsonwebtoken.Jwts;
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
import org.testcontainers.utility.DockerImageName;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class GeospatialServiceIntegrationTest {

    private static final KeyPair RSA_KEY_PAIR = generateRsaKeyPair();
    private static final String GREEN_RESIDENCY_ID = "11111111-1111-4111-8111-111111111101";
    private static final String MAJESTIC_STATION_ID = "22222222-2222-4222-8222-222222222101";

    private static final DockerImageName POSTGIS_IMAGE =
            DockerImageName.parse("postgis/postgis:16-3.4-alpine").asCompatibleSubstituteFor("postgres");

    @Container
    static final PostgreSQLContainer<?> POSTGIS = new PostgreSQLContainer<>(POSTGIS_IMAGE)
            .withDatabaseName("locator_geospatial")
            .withUsername("geospatial_user")
            .withPassword("geospatial_test_pw");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGIS::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGIS::getUsername);
        registry.add("spring.datasource.password", POSTGIS::getPassword);
        registry.add("locator.security.jwt.public-key-pem", () -> toPublicPem(RSA_KEY_PAIR));
        registry.add("locator.grpc.port", () -> "0");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private GrpcServerLifecycle grpcServerLifecycle;

    @Test
    void verifiesSeededDataProximityQueriesGeofenceVerificationAndGrpc() throws Exception {
        String customerToken = signToken(UUID.randomUUID(), "cust@locator.local", "CUSTOMER");
        String adminToken = signToken(UUID.randomUUID(), "admin@locator.local", "ADMIN");

        // 1. Seeded apartment complex & railway station have multiple entrances and handover points
        mockMvc.perform(get("/api/v1/geospatial/buildings/{id}/details", GREEN_RESIDENCY_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.building.name").value("Green Residency"))
                .andExpect(jsonPath("$.entrances.length()").value(3))
                .andExpect(jsonPath("$.handoverPoints.length()").value(3))
                .andExpect(jsonPath("$.landmarks.length()").value(1))
                .andExpect(jsonPath("$.accessPaths.length()").value(1));

        mockMvc.perform(get("/api/v1/geospatial/buildings/{id}/details", MAJESTIC_STATION_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.building.category").value("RAILWAY_STATION"))
                .andExpect(jsonPath("$.entrances.length()").value(3))
                .andExpect(jsonPath("$.handoverPoints.length()").value(2));

        // 2. PostGIS nearby entrances query ordered by geodesic distance
        mockMvc.perform(get("/api/v1/geospatial/entrances/nearby")
                        .param("latitude", "12.9717")
                        .param("longitude", "77.6419")
                        .param("radiusMeters", "300")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Gate 2 - Delivery & Two-Wheeler Entrance"))
                .andExpect(jsonPath("$[0].distanceMeters").isNumber());

        // 3. PostGIS nearby handover points query
        mockMvc.perform(get("/api/v1/geospatial/handover-points/nearby")
                        .param("latitude", "12.9784")
                        .param("longitude", "77.5728")
                        .param("radiusMeters", "400")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("East Concourse Designated Pickup Zone"));

        // 4. PostGIS polygon geofence check (inside vs outside)
        mockMvc.perform(post("/api/v1/geospatial/geofence/check")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": "%s",
                                  "coordinate": { "latitude": 12.9718, "longitude": 77.6412 },
                                  "radiusMeters": 50
                                }
                                """.formatted(GREEN_RESIDENCY_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.insideBoundary").value(true))
                .andExpect(jsonPath("$.withinRadius").value(true))
                .andExpect(jsonPath("$.distanceMeters").value(0.0));

        mockMvc.perform(post("/api/v1/geospatial/geofence/check")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": "%s",
                                  "coordinate": { "latitude": 12.9800, "longitude": 77.6500 },
                                  "radiusMeters": 50
                                }
                                """.formatted(GREEN_RESIDENCY_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.insideBoundary").value(false))
                .andExpect(jsonPath("$.withinRadius").value(false));

        // 5. Creating a new building & entrance must remain UNVERIFIED; only ADMIN can verify
        MvcResult newBuildingRes = mockMvc.perform(post("/api/v1/geospatial/buildings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Sunrise Towers",
                                  "address": "HSR Layout Sector 2, Bengaluru",
                                  "category": "APARTMENT_COMPLEX",
                                  "centroid": { "latitude": 12.9121, "longitude": 77.6446 }
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("UNVERIFIED"))
                .andReturn();
        String newBuildingId = objectMapper.readTree(newBuildingRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult newEntranceRes = mockMvc.perform(post("/api/v1/geospatial/entrances")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": "%s",
                                  "name": "South Gate",
                                  "entranceType": "MAIN_GATE",
                                  "coordinate": { "latitude": 12.9120, "longitude": 77.6445 }
                                }
                                """.formatted(newBuildingId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("UNVERIFIED"))
                .andReturn();
        String newEntranceId = objectMapper.readTree(newEntranceRes.getResponse().getContentAsString()).get("id").asText();

        // Customer cannot verify -> 403
        mockMvc.perform(patch("/api/v1/geospatial/verifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "entityType": "ENTRANCE",
                                  "entityId": "%s",
                                  "status": "VERIFIED",
                                  "reason": "Self verify attempt"
                                }
                                """.formatted(newEntranceId)))
                .andExpect(status().isForbidden());

        // Admin verifies -> VERIFIED + audit record + optional correction coordinate update
        mockMvc.perform(patch("/api/v1/geospatial/verifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "entityType": "ENTRANCE",
                                  "entityId": "%s",
                                  "status": "VERIFIED",
                                  "reason": "Confirmed on-site coordinates",
                                  "proposedLatitude": 12.9125,
                                  "proposedLongitude": 77.6449,
                                  "proposedAccessNotes": "Use South Gate service lane"
                                }
                                """.formatted(newEntranceId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previousStatus").value("UNVERIFIED"))
                .andExpect(jsonPath("$.newStatus").value("VERIFIED"));

        mockMvc.perform(get("/api/v1/geospatial/buildings/{buildingId}/entrances", newBuildingId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].coordinate.latitude").value(12.9125))
                .andExpect(jsonPath("$[0].coordinate.longitude").value(77.6449))
                .andExpect(jsonPath("$[0].accessibilityMetadata.verifiedAccessNotes").value("Use South Gate service lane"));

        // Non-admin geometry edit resets VERIFIED -> PENDING_REVIEW
        mockMvc.perform(put("/api/v1/geospatial/entrances/{id}", newEntranceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "buildingId": "%s",
                                  "name": "South Gate Moved",
                                  "entranceType": "MAIN_GATE",
                                  "coordinate": { "latitude": 12.9122, "longitude": 77.6447 }
                                }
                                """.formatted(newBuildingId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING_REVIEW"));

        // 6. Verify internal gRPC GeospatialQueryService
        ManagedChannel channel = ManagedChannelBuilder.forAddress("localhost", grpcServerLifecycle.getPort())
                .usePlaintext()
                .build();
        try {
            var stub = GeospatialQueryServiceGrpc.newBlockingStub(channel);
            var buildingDto = stub.getBuilding(GetBuildingRequest.newBuilder().setBuildingId(GREEN_RESIDENCY_ID).build());
            assertThat(buildingDto.getName()).isEqualTo("Green Residency");

            var nearby = stub.findNearbyEntrances(NearbyQueryRequest.newBuilder()
                    .setCoordinate(Coordinate.newBuilder().setLatitude(12.9717).setLongitude(77.6419).build())
                    .setRadiusMeters(300)
                    .setLimit(5)
                    .build());
            assertThat(nearby.getEntrancesList()).isNotEmpty();
            assertThat(nearby.getEntrances(0).getName()).isEqualTo("Gate 2 - Delivery & Two-Wheeler Entrance");
        } finally {
            channel.shutdownNow();
        }

        // 7. Health & OpenAPI check
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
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
