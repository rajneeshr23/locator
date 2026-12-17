package com.locator.navigation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.navigation.cache.RedisRouteCache;
import com.locator.navigation.clients.DeliveryOwnershipClient;
import com.locator.navigation.clients.DestinationLookupClient;
import com.locator.navigation.clients.GeospatialLookupClient;
import com.locator.navigation.config.NavigationProperties;
import com.locator.navigation.domain.entity.NavigationRouteEntity;
import com.locator.navigation.domain.model.TravelProfile;
import com.locator.navigation.dto.CoordinateDto;
import com.locator.navigation.dto.request.RouteRequest;
import com.locator.navigation.dto.response.RouteResponse;
import com.locator.navigation.messaging.OutboxWriter;
import com.locator.navigation.provider.MapboxNavigationProvider;
import com.locator.navigation.provider.MockNavigationProvider;
import com.locator.navigation.provider.NavigationProvider;
import com.locator.navigation.provider.NavigationProviderRegistry;
import com.locator.navigation.repository.NavigationRouteRepository;
import com.locator.navigation.repository.OutboxEventRepository;
import com.locator.navigation.service.NavigationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(MockitoExtension.class)
class NavigationServiceAndProviderUnitTest {

    @Mock
    private DestinationLookupClient destinationLookupClient;

    @Mock
    private GeospatialLookupClient geospatialLookupClient;

    @Mock
    private NavigationRouteRepository routeRepository;

    @Mock
    private RedisRouteCache routeCache;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private final LocatorUserPrincipal partner = new LocatorUserPrincipal(
            UUID.randomUUID(), "partner@locator.test", "DELIVERY_PARTNER"
    );

    @Test
    void rejectsInvalidCoordinatesAndMissingDestination() {
        NavigationProperties props = new NavigationProperties("mock", "", "https://api.mapbox.com/directions/v5", 300, 3000, "", "", false, "");
        NavigationService service = buildService(props);

        assertThatThrownBy(() -> service.generateRoute(
                partner,
                new RouteRequest(UUID.randomUUID(), new CoordinateDto(91.0, 77.5, null), new CoordinateDto(12.9, 77.6, null), null, null, null, TravelProfile.TWO_WHEELER, false),
                null
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("bounds");

        assertThatThrownBy(() -> service.generateRoute(
                partner,
                new RouteRequest(UUID.randomUUID(), new CoordinateDto(12.97, 77.59, null), null, null, null, null, TravelProfile.TWO_WHEELER, false),
                null
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("Either destination coordinate or destinationId");
    }

    @Test
    void mockProviderGeneratesStepsPolylineAndAlternativesAndResolvesHandoverGuidance() {
        UUID destinationId = UUID.randomUUID();
        UUID buildingId = UUID.randomUUID();
        UUID entranceId = UUID.randomUUID();
        UUID handoverId = UUID.randomUUID();

        when(destinationLookupClient.fetchDestination(destinationId, null)).thenReturn(Optional.of(
                new DestinationLookupClient.DestinationDetails(
                        destinationId,
                        buildingId,
                        "Skyline Apartments",
                        "Tower B",
                        "4",
                        "402",
                        "Beside bakery",
                        new CoordinateDto(12.9716, 77.5946, 5.0),
                        entranceId,
                        handoverId
                )
        ));
        when(geospatialLookupClient.resolveEntrance(entranceId, buildingId, null)).thenReturn(Optional.of(
                new GeospatialLookupClient.EntranceResolution(entranceId, buildingId, "Blue Gate 2", new CoordinateDto(12.9718, 77.5949, 4.0), "VERIFIED")
        ));
        when(geospatialLookupClient.resolveHandoverPoint(handoverId, buildingId, new CoordinateDto(12.9716, 77.5946, 5.0), null))
                .thenReturn(Optional.of(new GeospatialLookupClient.HandoverResolution(
                        handoverId, buildingId, "Security Cabin Counter", new CoordinateDto(12.9719, 77.5950, 4.0),
                        "Drop parcel with Tower B guard", "VERIFIED"
                )));
        when(geospatialLookupClient.fetchAccessPathInstructions(buildingId, null))
                .thenReturn(List.of("Enter Gate 2 barrier and bear left past visitor parking"));
        when(routeRepository.save(any(NavigationRouteEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        NavigationProperties props = new NavigationProperties("mock", "", "https://api.mapbox.com/directions/v5", 300, 3000, "", "", false, "");
        NavigationService service = buildService(props);

        RouteResponse response = service.generateRoute(
                partner,
                new RouteRequest(
                        UUID.randomUUID(),
                        new CoordinateDto(12.9680, 77.5900, 6.0),
                        null,
                        destinationId,
                        null,
                        null,
                        TravelProfile.TWO_WHEELER,
                        true
                ),
                null
        );

        assertThat(response.provider()).isEqualTo("mock");
        assertThat(response.destination().latitude()).isEqualTo(12.9719);
        assertThat(response.alternatives()).hasSize(1);
        assertThat(response.steps()).hasSize(3);
        assertThat(response.lastFiftyMetersGuidance().entranceName()).isEqualTo("Blue Gate 2");
        assertThat(response.lastFiftyMetersGuidance().handoverPointName()).isEqualTo("Security Cabin Counter");
        assertThat(response.lastFiftyMetersGuidance().accessPathInstructions()).hasSize(1);
    }

    @Test
    void mapboxProviderParsesDirectionsResponseAndHandlesErrors() {
        NavigationProperties props = new NavigationProperties(
                "mapbox", "pk.test-token", "https://api.mapbox.com/directions/v5", 300, 3000, "", "", false, ""
        );
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        MapboxNavigationProvider mapbox = new MapboxNavigationProvider(builder.build(), props);

        String mapboxJson = """
                {
                  "routes": [
                    {
                      "distance": 1420.5,
                      "duration": 210.4,
                      "geometry": "_p~iF~ps|U_ulLnnqC",
                      "legs": [
                        {
                          "steps": [
                            {
                              "distance": 820.5,
                              "duration": 120.0,
                              "name": "MG Road",
                              "maneuver": { "type": "depart", "modifier": "straight", "instruction": "Head north on MG Road", "location": [77.5900, 12.9680] }
                            },
                            {
                              "distance": 600.0,
                              "duration": 90.4,
                              "name": "Gate 2 Lane",
                              "maneuver": { "type": "arrive", "modifier": "right", "instruction": "Arrive at Gate 2", "location": [77.5950, 12.9719] }
                            }
                          ]
                        }
                      ]
                    },
                    {
                      "distance": 1680.0,
                      "duration": 245.0,
                      "geometry": "_p~iF~ps|U_seK_seK",
                      "legs": []
                    }
                  ]
                }
                """;

        server.expect(method(HttpMethod.GET))
                .andRespond(withSuccess(mapboxJson, MediaType.APPLICATION_JSON));

        NavigationProvider.ProviderRouteResult parsed = mapbox.calculateRoute(
                new NavigationProvider.ProviderRouteRequest(
                        new CoordinateDto(12.9680, 77.5900, null),
                        new CoordinateDto(12.9719, 77.5950, null),
                        TravelProfile.TWO_WHEELER,
                        true
                )
        );
        assertThat(parsed.provider()).isEqualTo("mapbox");
        assertThat(parsed.distanceMeters()).isEqualTo(1420.5);
        assertThat(parsed.steps()).hasSize(2);
        assertThat(parsed.alternatives()).hasSize(1);

        server.reset();
        server.expect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> mapbox.calculateRoute(
                new NavigationProvider.ProviderRouteRequest(
                        new CoordinateDto(12.9680, 77.5900, null),
                        new CoordinateDto(12.9719, 77.5950, null),
                        TravelProfile.DRIVING,
                        false
                )
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("503");

        NavigationProperties missingTokenProps = new NavigationProperties("mapbox", "", "https://api.mapbox.com/directions/v5", 300, 3000, "", "", false, "");
        MapboxNavigationProvider misconfigured = new MapboxNavigationProvider(RestClient.create(), missingTokenProps);
        assertThatThrownBy(() -> misconfigured.calculateRoute(
                new NavigationProvider.ProviderRouteRequest(
                        new CoordinateDto(12.9680, 77.5900, null),
                        new CoordinateDto(12.9719, 77.5950, null),
                        TravelProfile.DRIVING,
                        false
                )
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("MAPBOX_ACCESS_TOKEN");
    }

    @Test
    void routesToCustomerSelectedEntranceAmongThreeEntrances() {
        UUID destinationId = UUID.randomUUID();
        UUID buildingId = UUID.randomUUID();
        UUID selectedEntranceId = UUID.randomUUID();

        when(destinationLookupClient.fetchDestination(destinationId, null)).thenReturn(Optional.of(
                new DestinationLookupClient.DestinationDetails(
                        destinationId,
                        buildingId,
                        "Green Residency",
                        "Tower B",
                        "4",
                        "402",
                        "Opposite East Gate",
                        new CoordinateDto(12.9715, 77.6410, 5.0),
                        selectedEntranceId,
                        null
                )
        ));
        when(geospatialLookupClient.resolveEntrance(selectedEntranceId, buildingId, null)).thenReturn(Optional.of(
                new GeospatialLookupClient.EntranceResolution(
                        selectedEntranceId,
                        buildingId,
                        "East Delivery Gate 2",
                        new CoordinateDto(12.9724, 77.6426, 4.0),
                        "VERIFIED"
                )
        ));
        when(geospatialLookupClient.fetchAccessPathInstructions(buildingId, null))
                .thenReturn(List.of("Use East Delivery Gate 2 security lane"));
        when(routeRepository.save(any(NavigationRouteEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        NavigationService service = buildService(
                new NavigationProperties("mock", "", "https://api.mapbox.com/directions/v5", 300, 3000, "", "", false, "")
        );

        RouteResponse response = service.generateRoute(
                partner,
                new RouteRequest(
                        UUID.randomUUID(),
                        new CoordinateDto(12.9680, 77.6380, 6.0),
                        null,
                        destinationId,
                        selectedEntranceId,
                        null,
                        TravelProfile.TWO_WHEELER,
                        true
                ),
                null
        );

        assertThat(response.targetEntranceId()).isEqualTo(selectedEntranceId);
        assertThat(response.destination().latitude()).isEqualTo(12.9724);
        assertThat(response.destination().longitude()).isEqualTo(77.6426);
        assertThat(response.lastFiftyMetersGuidance().entranceName()).isEqualTo("East Delivery Gate 2");
    }

    @Test
    void customerDeliveryOwnershipAllowsOwnerAndBlocksOtherCustomerOnActiveRoute() {
        UUID deliveryId = UUID.randomUUID();
        UUID ownerCustomerId = UUID.randomUUID();
        UUID otherCustomerId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DeliveryOwnershipClient ownershipClient = new DeliveryOwnershipClient(
                builder.build(),
                "http://delivery-service:8083",
                true
        );

        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        NavigationProperties props = new NavigationProperties("mock", "", "https://api.mapbox.com/directions/v5", 300, 3000, "", "", false, "");
        NavigationProviderRegistry registry = new NavigationProviderRegistry(List.of(new MockNavigationProvider()), props);
        NavigationService securedService = new NavigationService(
                registry, destinationLookupClient, geospatialLookupClient, ownershipClient,
                routeRepository, routeCache, new OutboxWriter(outboxEventRepository, mapper), mapper
        );

        NavigationRouteEntity route = new NavigationRouteEntity(
                UUID.randomUUID(), deliveryId, partnerId, UUID.randomUUID(), null, null,
                "mock", TravelProfile.TWO_WHEELER, 12.9700, 77.5900, 12.9720, 77.5940,
                400.0, 45L, "_p~iF~ps|U", "[]", "[]", "[]", null, null, null
        );
        when(routeCache.getActiveDeliveryRoute(deliveryId)).thenReturn(Optional.empty());
        when(routeRepository.findTopByDeliveryIdAndActiveTrueOrderByCreatedAtDesc(deliveryId)).thenReturn(Optional.of(route));

        String deliveryJson = "{\"id\":\"" + deliveryId + "\",\"customerId\":\"" + ownerCustomerId
                + "\",\"deliveryPartnerId\":\"" + partnerId + "\"}";

        server.expect(method(HttpMethod.GET)).andRespond(withSuccess(deliveryJson, MediaType.APPLICATION_JSON));
        RouteResponse owned = securedService.getActiveDeliveryRoute(
                new LocatorUserPrincipal(ownerCustomerId, "owner@locator.dev", "CUSTOMER"),
                deliveryId,
                "Bearer cust-token"
        );
        assertThat(owned.deliveryId()).isEqualTo(deliveryId);
        server.verify();

        server.reset();
        server.expect(method(HttpMethod.GET)).andRespond(withSuccess(deliveryJson, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> securedService.getActiveDeliveryRoute(
                new LocatorUserPrincipal(otherCustomerId, "other@locator.dev", "CUSTOMER"),
                deliveryId,
                "Bearer other-token"
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("not permitted");
        server.verify();
    }

    private NavigationService buildService(NavigationProperties props) {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        NavigationProviderRegistry registry = new NavigationProviderRegistry(List.of(new MockNavigationProvider()), props);
        return new NavigationService(
                registry,
                destinationLookupClient,
                geospatialLookupClient,
                routeRepository,
                routeCache,
                new OutboxWriter(outboxEventRepository, mapper),
                mapper
        );
    }
}
