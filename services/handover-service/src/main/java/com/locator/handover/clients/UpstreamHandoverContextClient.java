package com.locator.handover.clients;

import com.fasterxml.jackson.databind.JsonNode;
import com.locator.handover.config.HandoverProperties;
import com.locator.handover.domain.model.HandoverPointType;
import com.locator.handover.domain.model.VerificationStatus;
import com.locator.handover.dto.CandidatePointInput;
import com.locator.handover.dto.CoordinateDto;
import com.locator.proto.common.v1.Coordinate;
import com.locator.proto.geospatial.v1.EntranceDto;
import com.locator.proto.geospatial.v1.GeospatialQueryServiceGrpc;
import com.locator.proto.geospatial.v1.HandoverPointDto;
import com.locator.proto.geospatial.v1.NearbyEntrancesResponse;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class UpstreamHandoverContextClient {

    private static final Logger log = LoggerFactory.getLogger(UpstreamHandoverContextClient.class);

    public record DeliveryContext(
            UUID deliveryId,
            UUID destinationId,
            UUID selectedEntranceId,
            UUID selectedHandoverPointId,
            UUID customerId,
            UUID deliveryPartnerId
    ) {
        public DeliveryContext(UUID deliveryId, UUID destinationId, UUID selectedEntranceId, UUID selectedHandoverPointId) {
            this(deliveryId, destinationId, selectedEntranceId, selectedHandoverPointId, null, null);
        }
    }

    public record DestinationContext(
            UUID destinationId,
            UUID buildingId,
            CoordinateDto coordinate,
            UUID preferredEntranceId,
            UUID preferredHandoverPointId
    ) {}

    private final RestClient restClient;
    private final HandoverProperties properties;
    private ManagedChannel channel;

    public UpstreamHandoverContextClient(RestClient restClient, HandoverProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    public Optional<DeliveryContext> fetchDelivery(UUID deliveryId, String bearerToken) {
        if (deliveryId == null || isBlank(properties.deliveryServiceUrl())) {
            return Optional.empty();
        }
        try {
            String url = trimSlash(properties.deliveryServiceUrl()) + "/api/v1/deliveries/" + deliveryId;
            JsonNode node = getJson(url, bearerToken);
            if (node == null || !node.hasNonNull("id")) {
                return Optional.empty();
            }
            return Optional.of(new DeliveryContext(
                    deliveryId,
                    uuidOrNull(node.path("destinationId")),
                    uuidOrNull(node.path("selectedEntranceId")),
                    uuidOrNull(node.path("selectedHandoverPointId")),
                    uuidOrNull(node.path("customerId")),
                    uuidOrNull(node.path("deliveryPartnerId"))
            ));
        } catch (Exception ex) {
            log.debug("Delivery lookup failed for {}: {}", deliveryId, ex.getMessage());
            return Optional.empty();
        }
    }

    public Optional<DestinationContext> fetchDestination(UUID destinationId, String bearerToken) {
        if (destinationId == null || isBlank(properties.destinationServiceUrl())) {
            return Optional.empty();
        }
        try {
            String url = trimSlash(properties.destinationServiceUrl()) + "/api/v1/destinations/" + destinationId;
            JsonNode node = getJson(url, bearerToken);
            if (node == null || !node.hasNonNull("id")) {
                return Optional.empty();
            }
            JsonNode coord = node.path("coordinate");
            CoordinateDto coordDto = coord.hasNonNull("latitude") && coord.hasNonNull("longitude")
                    ? new CoordinateDto(coord.get("latitude").asDouble(), coord.get("longitude").asDouble(), null)
                    : null;
            return Optional.of(new DestinationContext(
                    destinationId,
                    uuidOrNull(node.path("buildingId")),
                    coordDto,
                    uuidOrNull(node.path("preferredEntranceId")),
                    uuidOrNull(node.path("preferredHandoverPointId"))
            ));
        } catch (Exception ex) {
            log.debug("Destination lookup failed for {}: {}", destinationId, ex.getMessage());
            return Optional.empty();
        }
    }

    public List<CandidatePointInput> fetchCandidates(
            UUID buildingId,
            CoordinateDto nearCoordinate,
            String bearerToken
    ) {
        Map<UUID, CandidatePointInput> dedup = new LinkedHashMap<>();

        if (properties.geospatialGrpcEnabled() && nearCoordinate != null) {
            fetchViaGrpc(nearCoordinate, dedup);
        }

        if (dedup.isEmpty() && buildingId != null && !isBlank(properties.geospatialServiceUrl())) {
            fetchBuildingDetailsViaRest(buildingId, bearerToken, dedup);
        }

        if (dedup.isEmpty() && nearCoordinate != null && !isBlank(properties.geospatialServiceUrl())) {
            fetchNearbyViaRest(nearCoordinate, bearerToken, dedup);
        }

        return new ArrayList<>(dedup.values());
    }

    private void fetchViaGrpc(CoordinateDto coord, Map<UUID, CandidatePointInput> out) {
        try {
            GeospatialQueryServiceGrpc.GeospatialQueryServiceBlockingStub stub =
                    GeospatialQueryServiceGrpc.newBlockingStub(getOrCreateChannel())
                            .withDeadlineAfter(1000, TimeUnit.MILLISECONDS);
            NearbyQueryRequest req = NearbyQueryRequest.newBuilder()
                    .setCoordinate(Coordinate.newBuilder()
                            .setLatitude(coord.latitude())
                            .setLongitude(coord.longitude())
                            .build())
                    .setRadiusMeters(500)
                    .setLimit(20)
                    .build();

            NearbyHandoverPointsResponse handovers = stub.findNearbyHandoverPoints(req);
            for (HandoverPointDto dto : handovers.getHandoverPointsList()) {
                UUID id = UUID.fromString(dto.getId());
                out.put(id, new CandidatePointInput(
                        id,
                        dto.getName(),
                        HandoverPointType.parseLenient(dto.getPointType()),
                        new CoordinateDto(dto.getCoordinate().getLatitude(), dto.getCoordinate().getLongitude(), null),
                        VerificationStatus.parseLenient(dto.getVerificationStatus().name()),
                        dto.getAccessible(),
                        false,
                        false,
                        false,
                        List.of(),
                        dto.getNavigationInstructions()
                ));
            }

            NearbyEntrancesResponse entrances = stub.findNearbyEntrances(req);
            for (EntranceDto dto : entrances.getEntrancesList()) {
                UUID id = UUID.fromString(dto.getId());
                out.putIfAbsent(id, new CandidatePointInput(
                        id,
                        dto.getName(),
                        HandoverPointType.parseLenient(dto.getEntranceType()),
                        new CoordinateDto(dto.getCoordinate().getLatitude(), dto.getCoordinate().getLongitude(), null),
                        VerificationStatus.parseLenient(dto.getVerificationStatus().name()),
                        null,
                        dto.getRestricted(),
                        false,
                        false,
                        dto.getRestricted() ? List.of("Restricted entrance") : List.of(),
                        null
                ));
            }
        } catch (Exception ex) {
            log.debug("Geospatial gRPC candidate lookup failed: {}", ex.getMessage());
        }
    }

    private void fetchBuildingDetailsViaRest(
            UUID buildingId,
            String bearerToken,
            Map<UUID, CandidatePointInput> out
    ) {
        try {
            String url = trimSlash(properties.geospatialServiceUrl())
                    + "/api/v1/geospatial/buildings/" + buildingId + "/details";
            JsonNode details = getJson(url, bearerToken);
            if (details == null) {
                return;
            }
            parseHandoverArray(details.path("handoverPoints"), out);
            parseEntranceArray(details.path("entrances"), out);
        } catch (Exception ex) {
            log.debug("Geospatial building details lookup failed for {}: {}", buildingId, ex.getMessage());
        }
    }

    private void fetchNearbyViaRest(
            CoordinateDto coord,
            String bearerToken,
            Map<UUID, CandidatePointInput> out
    ) {
        try {
            String base = trimSlash(properties.geospatialServiceUrl());
            String query = "?latitude=" + coord.latitude() + "&longitude=" + coord.longitude() + "&radiusMeters=500&limit=20";
            parseHandoverArray(getJson(base + "/api/v1/geospatial/handover-points/nearby" + query, bearerToken), out);
            parseEntranceArray(getJson(base + "/api/v1/geospatial/entrances/nearby" + query, bearerToken), out);
        } catch (Exception ex) {
            log.debug("Geospatial nearby lookup failed: {}", ex.getMessage());
        }
    }

    private void parseHandoverArray(JsonNode arr, Map<UUID, CandidatePointInput> out) {
        if (arr == null || !arr.isArray()) {
            return;
        }
        for (JsonNode n : arr) {
            UUID id = uuidOrNull(n.path("id"));
            if (id == null) {
                continue;
            }
            JsonNode coord = n.path("coordinate");
            CoordinateDto coordDto = coord.hasNonNull("latitude") && coord.hasNonNull("longitude")
                    ? new CoordinateDto(coord.get("latitude").asDouble(), coord.get("longitude").asDouble(), null)
                    : null;
            Boolean accessible = n.hasNonNull("accessible")
                    ? n.get("accessible").asBoolean()
                    : extractAccessible(n.path("accessibilityMetadata"));
            List<String> restrictions = new ArrayList<>();
            restrictions.addAll(extractRestrictions(n.path("restrictions")));
            restrictions.addAll(extractRestrictions(n.path("accessRestrictions")));
            JsonNode meta = n.path("accessibilityMetadata");
            boolean restricted = n.path("restricted").asBoolean(false)
                    || meta.path("restricted").asBoolean(false)
                    || !n.path("accessRestrictions").isMissingNode() && !n.path("accessRestrictions").isEmpty();
            boolean closed = n.path("closed").asBoolean(false) || meta.path("closed").asBoolean(false);
            boolean unsafe = n.path("unsafe").asBoolean(false) || meta.path("unsafe").asBoolean(false);

            out.put(id, new CandidatePointInput(
                    id,
                    n.path("name").asText("Handover Point"),
                    HandoverPointType.parseLenient(n.path("pointType").asText()),
                    coordDto,
                    VerificationStatus.parseLenient(n.path("verificationStatus").asText()),
                    accessible,
                    restricted,
                    closed,
                    unsafe,
                    restrictions,
                    textOrNull(n.path("navigationInstructions"))
            ));
        }
    }

    private void parseEntranceArray(JsonNode arr, Map<UUID, CandidatePointInput> out) {
        if (arr == null || !arr.isArray()) {
            return;
        }
        for (JsonNode n : arr) {
            UUID id = uuidOrNull(n.path("id"));
            if (id == null || out.containsKey(id)) {
                continue;
            }
            JsonNode coord = n.path("coordinate");
            CoordinateDto coordDto = coord.hasNonNull("latitude") && coord.hasNonNull("longitude")
                    ? new CoordinateDto(coord.get("latitude").asDouble(), coord.get("longitude").asDouble(), null)
                    : null;
            boolean restricted = n.path("restricted").asBoolean(false);
            List<String> restrictions = extractRestrictions(n.path("accessRestrictions"));
            if (restricted && restrictions.isEmpty()) {
                restrictions = List.of("Restricted entrance");
            }
            Boolean accessible = extractAccessible(n.path("accessibilityMetadata"));

            out.put(id, new CandidatePointInput(
                    id,
                    n.path("name").asText("Entrance"),
                    HandoverPointType.parseLenient(n.path("entranceType").asText()),
                    coordDto,
                    VerificationStatus.parseLenient(n.path("verificationStatus").asText()),
                    accessible,
                    restricted,
                    false,
                    false,
                    restrictions,
                    null
            ));
        }
    }

    private Boolean extractAccessible(JsonNode meta) {
        if (meta == null || meta.isNull() || !meta.isObject()) {
            return null;
        }
        if (meta.hasNonNull("accessible")) {
            return meta.get("accessible").asBoolean();
        }
        if (meta.hasNonNull("wheelchairAccessible")) {
            return meta.get("wheelchairAccessible").asBoolean();
        }
        return null;
    }

    private List<String> extractRestrictions(JsonNode node) {
        List<String> out = new ArrayList<>();
        if (node == null || node.isNull()) {
            return out;
        }
        if (node.isArray()) {
            node.forEach(item -> {
                String txt = item.asText("").trim();
                if (!txt.isEmpty()) out.add(txt);
            });
        } else if (node.isObject()) {
            node.fields().forEachRemaining(e -> {
                if (e.getValue().asBoolean(false)) {
                    out.add(e.getKey());
                } else {
                    String val = e.getValue().asText("").trim();
                    if (!val.isEmpty()) out.add(e.getKey() + ": " + val);
                }
            });
        }
        return out;
    }

    private JsonNode getJson(String url, String bearerToken) {
        if (!isBlank(bearerToken)) {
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

    private UUID uuidOrNull(JsonNode node) {
        if (node == null || node.isNull() || node.asText().isBlank()) {
            return null;
        }
        return UUID.fromString(node.asText());
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isNull() || node.asText().isBlank()) {
            return null;
        }
        return node.asText();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private String trimSlash(String s) {
        return s.replaceAll("/+$", "");
    }
}
