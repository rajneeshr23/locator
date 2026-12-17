package com.locator.navigation.clients;

import com.fasterxml.jackson.databind.JsonNode;
import com.locator.navigation.config.NavigationProperties;
import com.locator.navigation.dto.CoordinateDto;
import com.locator.proto.common.v1.Coordinate;
import com.locator.proto.geospatial.v1.EntranceDto;
import com.locator.proto.geospatial.v1.GeospatialQueryServiceGrpc;
import com.locator.proto.geospatial.v1.GetEntranceRequest;
import com.locator.proto.geospatial.v1.HandoverPointDto;
import com.locator.proto.geospatial.v1.NearbyHandoverPointsResponse;
import com.locator.proto.geospatial.v1.NearbyQueryRequest;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class GeospatialLookupClient {

    private static final Logger log = LoggerFactory.getLogger(GeospatialLookupClient.class);

    public record EntranceResolution(
            UUID id,
            UUID buildingId,
            String name,
            CoordinateDto coordinate,
            String verificationStatus
    ) {}

    public record HandoverResolution(
            UUID id,
            UUID buildingId,
            String name,
            CoordinateDto coordinate,
            String navigationInstructions,
            String verificationStatus
    ) {}

    private final RestClient restClient;
    private final NavigationProperties properties;
    private ManagedChannel channel;

    public GeospatialLookupClient(RestClient restClient, NavigationProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    public Optional<EntranceResolution> resolveEntrance(
            UUID entranceId,
            UUID buildingId,
            String bearerToken
    ) {
        if (entranceId == null) {
            return Optional.empty();
        }
        if (properties.geospatialGrpcEnabled()) {
            try {
                GeospatialQueryServiceGrpc.GeospatialQueryServiceBlockingStub stub =
                        GeospatialQueryServiceGrpc.newBlockingStub(getOrCreateChannel())
                                .withDeadlineAfter(800, TimeUnit.MILLISECONDS);
                EntranceDto dto = stub.getEntrance(GetEntranceRequest.newBuilder()
                        .setEntranceId(entranceId.toString())
                        .build());
                return Optional.of(new EntranceResolution(
                        UUID.fromString(dto.getId()),
                        UUID.fromString(dto.getBuildingId()),
                        dto.getName(),
                        new CoordinateDto(dto.getCoordinate().getLatitude(), dto.getCoordinate().getLongitude(), null),
                        dto.getVerificationStatus().name()
                ));
            } catch (Exception ex) {
                log.debug("gRPC GetEntrance fallback to REST for {}: {}", entranceId, ex.getMessage());
            }
        }
        if (buildingId == null || properties.geospatialServiceUrl() == null || properties.geospatialServiceUrl().isBlank()) {
            return Optional.empty();
        }
        try {
            String url = properties.geospatialServiceUrl().replaceAll("/+$", "")
                    + "/api/v1/geospatial/buildings/" + buildingId + "/entrances";
            JsonNode arr = getJson(url, bearerToken);
            if (arr != null && arr.isArray()) {
                for (JsonNode node : arr) {
                    if (entranceId.toString().equals(node.path("id").asText())) {
                        JsonNode coord = node.path("coordinate");
                        return Optional.of(new EntranceResolution(
                                entranceId,
                                buildingId,
                                node.path("name").asText("Entrance"),
                                new CoordinateDto(coord.path("latitude").asDouble(), coord.path("longitude").asDouble(), null),
                                node.path("verificationStatus").asText("UNVERIFIED")
                        ));
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("REST entrance lookup failed for {}: {}", entranceId, ex.getMessage());
        }
        return Optional.empty();
    }

    public Optional<HandoverResolution> resolveHandoverPoint(
            UUID handoverPointId,
            UUID buildingId,
            CoordinateDto nearCoordinate,
            String bearerToken
    ) {
        if (handoverPointId == null) {
            return Optional.empty();
        }
        if (properties.geospatialGrpcEnabled() && nearCoordinate != null) {
            try {
                GeospatialQueryServiceGrpc.GeospatialQueryServiceBlockingStub stub =
                        GeospatialQueryServiceGrpc.newBlockingStub(getOrCreateChannel())
                                .withDeadlineAfter(800, TimeUnit.MILLISECONDS);
                NearbyHandoverPointsResponse nearby = stub.findNearbyHandoverPoints(
                        NearbyQueryRequest.newBuilder()
                                .setCoordinate(Coordinate.newBuilder()
                                        .setLatitude(nearCoordinate.latitude())
                                        .setLongitude(nearCoordinate.longitude())
                                        .build())
                                .setRadiusMeters(300)
                                .setLimit(20)
                                .build()
                );
                for (HandoverPointDto dto : nearby.getHandoverPointsList()) {
                    if (handoverPointId.toString().equals(dto.getId())) {
                        return Optional.of(new HandoverResolution(
                                handoverPointId,
                                UUID.fromString(dto.getBuildingId()),
                                dto.getName(),
                                new CoordinateDto(dto.getCoordinate().getLatitude(), dto.getCoordinate().getLongitude(), null),
                                dto.getNavigationInstructions(),
                                dto.getVerificationStatus().name()
                        ));
                    }
                }
            } catch (Exception ex) {
                log.debug("gRPC FindNearbyHandoverPoints fallback to REST for {}: {}", handoverPointId, ex.getMessage());
            }
        }
        if (buildingId == null || properties.geospatialServiceUrl() == null || properties.geospatialServiceUrl().isBlank()) {
            return Optional.empty();
        }
        try {
            String url = properties.geospatialServiceUrl().replaceAll("/+$", "")
                    + "/api/v1/geospatial/buildings/" + buildingId + "/handover-points";
            JsonNode arr = getJson(url, bearerToken);
            if (arr != null && arr.isArray()) {
                for (JsonNode node : arr) {
                    if (handoverPointId.toString().equals(node.path("id").asText())) {
                        JsonNode coord = node.path("coordinate");
                        return Optional.of(new HandoverResolution(
                                handoverPointId,
                                buildingId,
                                node.path("name").asText("Handover Point"),
                                new CoordinateDto(coord.path("latitude").asDouble(), coord.path("longitude").asDouble(), null),
                                node.path("navigationInstructions").asText(null),
                                node.path("verificationStatus").asText("UNVERIFIED")
                        ));
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("REST handover lookup failed for {}: {}", handoverPointId, ex.getMessage());
        }
        return Optional.empty();
    }

    public List<String> fetchAccessPathInstructions(UUID buildingId, String bearerToken) {
        if (buildingId == null || properties.geospatialServiceUrl() == null || properties.geospatialServiceUrl().isBlank()) {
            return List.of();
        }
        try {
            String url = properties.geospatialServiceUrl().replaceAll("/+$", "")
                    + "/api/v1/geospatial/buildings/" + buildingId + "/access-paths";
            JsonNode arr = getJson(url, bearerToken);
            List<String> instructions = new ArrayList<>();
            if (arr != null && arr.isArray()) {
                for (JsonNode node : arr) {
                    String instr = node.path("instructions").asText("").trim();
                    if (!instr.isEmpty()) {
                        instructions.add(instr);
                        continue;
                    }
                    JsonNode meta = node.path("accessibilityMetadata");
                    String metaInstr = meta.path("instructions").asText("").trim();
                    if (metaInstr.isEmpty()) {
                        metaInstr = meta.path("notes").asText("").trim();
                    }
                    if (!metaInstr.isEmpty()) {
                        instructions.add(metaInstr);
                    } else {
                        String pathType = node.path("pathType").asText("").trim();
                        if (!pathType.isEmpty()) {
                            String formatted = "Follow " + pathType.replace('_', ' ').toLowerCase() + " access path";
                            String surface = meta.path("surface").asText("").trim();
                            if (!surface.isEmpty()) {
                                formatted += " (" + surface + ")";
                            }
                            instructions.add(formatted);
                        }
                    }
                }
            }
            return instructions;
        } catch (Exception ex) {
            log.debug("Access path lookup failed for building {}: {}", buildingId, ex.getMessage());
            return List.of();
        }
    }

    private JsonNode getJson(String url, String bearerToken) {
        if (bearerToken != null && !bearerToken.isBlank()) {
            return restClient.get().uri(url).header(HttpHeaders.AUTHORIZATION, bearerToken).retrieve().body(JsonNode.class);
        }
        return restClient.get().uri(url).retrieve().body(JsonNode.class);
    }

    private synchronized ManagedChannel getOrCreateChannel() {
        if (channel == null || channel.isShutdown()) {
            channel = ManagedChannelBuilder.forTarget(properties.geospatialGrpcTarget()).usePlaintext().build();
        }
        return channel;
    }

    @PreDestroy
    void shutdown() {
        if (channel != null) {
            channel.shutdownNow();
        }
    }
}
