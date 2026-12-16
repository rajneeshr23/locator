package com.locator.navigation.clients;

import com.fasterxml.jackson.databind.JsonNode;
import com.locator.navigation.config.NavigationProperties;
import com.locator.navigation.dto.CoordinateDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;
import java.util.UUID;

@Component
public class DestinationLookupClient {

    private static final Logger log = LoggerFactory.getLogger(DestinationLookupClient.class);

    public record DestinationDetails(
            UUID id,
            UUID buildingId,
            String buildingName,
            String tower,
            String floor,
            String flatNumber,
            String landmarkNotes,
            CoordinateDto coordinate,
            UUID preferredEntranceId,
            UUID preferredHandoverPointId
    ) {}

    private final RestClient restClient;
    private final NavigationProperties properties;

    public DestinationLookupClient(RestClient restClient, NavigationProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    public Optional<DestinationDetails> fetchDestination(UUID destinationId, String bearerToken) {
        if (destinationId == null || properties.destinationServiceUrl() == null || properties.destinationServiceUrl().isBlank()) {
            return Optional.empty();
        }
        String url = properties.destinationServiceUrl().replaceAll("/+$", "") + "/api/v1/destinations/" + destinationId;
        try {
            RestClient.RequestHeadersSpec<?> spec = restClient.get().uri(url);
            if (bearerToken != null && !bearerToken.isBlank()) {
                spec = restClient.get().uri(url).header(HttpHeaders.AUTHORIZATION, bearerToken);
            }
            JsonNode node = spec.retrieve().body(JsonNode.class);
            if (node == null || !node.hasNonNull("id")) {
                return Optional.empty();
            }
            JsonNode coord = node.path("coordinate");
            CoordinateDto dto = coord.hasNonNull("latitude") && coord.hasNonNull("longitude")
                    ? new CoordinateDto(coord.get("latitude").asDouble(), coord.get("longitude").asDouble(),
                    coord.hasNonNull("accuracyMeters") ? coord.get("accuracyMeters").asDouble() : null)
                    : null;

            return Optional.of(new DestinationDetails(
                    UUID.fromString(node.get("id").asText()),
                    parseUuidOrNull(node.path("buildingId")),
                    textOrNull(node.path("buildingName")),
                    textOrNull(node.path("tower")),
                    textOrNull(node.path("floor")),
                    textOrNull(node.path("flatNumber")),
                    textOrNull(node.path("landmarkNotes")),
                    dto,
                    parseUuidOrNull(node.path("preferredEntranceId")),
                    parseUuidOrNull(node.path("preferredHandoverPointId"))
            ));
        } catch (Exception ex) {
            log.debug("Destination lookup failed for {}: {}", destinationId, ex.getMessage());
            return Optional.empty();
        }
    }

    private UUID parseUuidOrNull(JsonNode node) {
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
}
