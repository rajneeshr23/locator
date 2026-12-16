package com.locator.navigation.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.locator.common.error.LocatorException;
import com.locator.navigation.config.NavigationProperties;
import com.locator.navigation.domain.model.TravelProfile;
import com.locator.navigation.dto.CoordinateDto;
import com.locator.navigation.dto.ManeuverStepDto;
import com.locator.navigation.dto.RouteAlternativeDto;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.List;

/**
 * Mapbox Directions API v5 adapter. Converts Mapbox responses into provider-independent
 * Locator routing models so Mapbox DTOs never leak beyond this adapter.
 */
@Component
public class MapboxNavigationProvider implements NavigationProvider {

    private final RestClient restClient;
    private final NavigationProperties properties;

    public MapboxNavigationProvider(RestClient restClient, NavigationProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public String providerId() {
        return "mapbox";
    }

    @Override
    public ProviderRouteResult calculateRoute(ProviderRouteRequest request) {
        String token = properties.mapboxAccessToken();
        if (token == null || token.isBlank()) {
            throw LocatorException.badRequest(
                    "NAVIGATION_PROVIDER_MISCONFIGURED",
                    "MAPBOX_ACCESS_TOKEN must be configured when NAVIGATION_PROVIDER=mapbox"
            );
        }

        String mapboxProfile = toMapboxProfile(request.profile());
        String baseUrl = properties.mapboxBaseUrl().replaceAll("/+$", "");
        String coordinates = request.origin().longitude() + "," + request.origin().latitude()
                + ";" + request.destination().longitude() + "," + request.destination().latitude();

        String uri = baseUrl + "/" + mapboxProfile + "/" + coordinates
                + "?alternatives=" + request.includeAlternatives()
                + "&geometries=polyline&steps=true&overview=full&access_token=" + token;

        JsonNode body;
        try {
            body = restClient.get().uri(uri).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            throw LocatorException.badGateway(
                    "NAVIGATION_PROVIDER_ERROR",
                    "Mapbox Directions API returned HTTP " + ex.getStatusCode().value(),
                    ex
            );
        } catch (RestClientException ex) {
            throw LocatorException.badGateway(
                    "NAVIGATION_PROVIDER_UNAVAILABLE",
                    "Failed to reach Mapbox Directions API",
                    ex
            );
        }

        if (body == null || !body.path("routes").isArray() || body.path("routes").isEmpty()) {
            throw LocatorException.badGateway(
                    "NAVIGATION_NO_ROUTE_FOUND",
                    "Mapbox Directions API returned no usable routes",
                    null
            );
        }

        JsonNode routes = body.get("routes");
        JsonNode primary = routes.get(0);
        List<ManeuverStepDto> primarySteps = parseSteps(primary);

        List<RouteAlternativeDto> alternatives = new ArrayList<>();
        for (int i = 1; i < routes.size(); i++) {
            JsonNode alt = routes.get(i);
            alternatives.add(new RouteAlternativeDto(
                    i,
                    "Alternative route " + i,
                    alt.path("distance").asDouble(),
                    Math.round(alt.path("duration").asDouble()),
                    alt.path("geometry").asText(""),
                    parseSteps(alt)
            ));
        }

        return new ProviderRouteResult(
                providerId(),
                primary.path("distance").asDouble(),
                Math.round(primary.path("duration").asDouble()),
                primary.path("geometry").asText(""),
                primarySteps,
                alternatives
        );
    }

    private List<ManeuverStepDto> parseSteps(JsonNode routeNode) {
        List<ManeuverStepDto> steps = new ArrayList<>();
        JsonNode legs = routeNode.path("legs");
        if (!legs.isArray()) {
            return steps;
        }
        for (JsonNode leg : legs) {
            JsonNode rawSteps = leg.path("steps");
            if (!rawSteps.isArray()) {
                continue;
            }
            for (JsonNode step : rawSteps) {
                JsonNode maneuver = step.path("maneuver");
                JsonNode loc = maneuver.path("location");
                CoordinateDto coord = loc.isArray() && loc.size() >= 2
                        ? new CoordinateDto(loc.get(1).asDouble(), loc.get(0).asDouble(), null)
                        : null;
                steps.add(new ManeuverStepDto(
                        maneuver.path("instruction").asText("Continue"),
                        step.path("distance").asDouble(),
                        Math.round(step.path("duration").asDouble()),
                        maneuver.path("type").asText("turn"),
                        maneuver.path("modifier").asText(null),
                        step.path("name").asText(""),
                        coord
                ));
            }
        }
        return steps;
    }

    private String toMapboxProfile(TravelProfile profile) {
        return switch (profile != null ? profile : TravelProfile.TWO_WHEELER) {
            case DRIVING -> "mapbox/driving-traffic";
            case TWO_WHEELER -> "mapbox/driving";
            case WALKING -> "mapbox/walking";
        };
    }
}
