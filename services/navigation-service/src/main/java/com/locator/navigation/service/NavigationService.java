package com.locator.navigation.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.navigation.cache.RedisRouteCache;
import com.locator.navigation.clients.DeliveryOwnershipClient;
import com.locator.navigation.clients.DestinationLookupClient;
import com.locator.navigation.clients.GeospatialLookupClient;
import com.locator.navigation.domain.entity.NavigationRouteEntity;
import com.locator.navigation.domain.event.RouteGeneratedPayload;
import com.locator.navigation.domain.model.TravelProfile;
import com.locator.navigation.dto.CoordinateDto;
import com.locator.navigation.dto.LastFiftyMetersGuidanceDto;
import com.locator.navigation.dto.ManeuverStepDto;
import com.locator.navigation.dto.RouteAlternativeDto;
import com.locator.navigation.dto.request.RecalculateRouteRequest;
import com.locator.navigation.dto.request.RouteRequest;
import com.locator.navigation.dto.response.RouteResponse;
import com.locator.navigation.messaging.OutboxWriter;
import com.locator.navigation.provider.NavigationProvider;
import com.locator.navigation.provider.NavigationProviderRegistry;
import com.locator.navigation.repository.NavigationRouteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class NavigationService {

    private static final TypeReference<List<ManeuverStepDto>> STEPS_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<String>> INSTRUCTIONS_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<RouteAlternativeDto>> ALTS_TYPE = new TypeReference<>() {};

    private final NavigationProviderRegistry providerRegistry;
    private final DestinationLookupClient destinationLookupClient;
    private final GeospatialLookupClient geospatialLookupClient;
    private final DeliveryOwnershipClient deliveryOwnershipClient;
    private final NavigationRouteRepository routeRepository;
    private final RedisRouteCache routeCache;
    private final OutboxWriter outboxWriter;
    private final ObjectMapper objectMapper;

    @Value("${locator.kafka.topics.route-generated:locator.navigation.route-generated.v1}")
    private String routeGeneratedTopic;

    public NavigationService(
            NavigationProviderRegistry providerRegistry,
            DestinationLookupClient destinationLookupClient,
            GeospatialLookupClient geospatialLookupClient,
            NavigationRouteRepository routeRepository,
            RedisRouteCache routeCache,
            OutboxWriter outboxWriter,
            ObjectMapper objectMapper
    ) {
        this(
                providerRegistry,
                destinationLookupClient,
                geospatialLookupClient,
                null,
                routeRepository,
                routeCache,
                outboxWriter,
                objectMapper
        );
    }

    @Autowired
    public NavigationService(
            NavigationProviderRegistry providerRegistry,
            DestinationLookupClient destinationLookupClient,
            GeospatialLookupClient geospatialLookupClient,
            DeliveryOwnershipClient deliveryOwnershipClient,
            NavigationRouteRepository routeRepository,
            RedisRouteCache routeCache,
            OutboxWriter outboxWriter,
            ObjectMapper objectMapper
    ) {
        this.providerRegistry = providerRegistry;
        this.destinationLookupClient = destinationLookupClient;
        this.geospatialLookupClient = geospatialLookupClient;
        this.deliveryOwnershipClient = deliveryOwnershipClient;
        this.routeRepository = routeRepository;
        this.routeCache = routeCache;
        this.outboxWriter = outboxWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public RouteResponse generateRoute(
            LocatorUserPrincipal principal,
            RouteRequest request,
            String bearerToken
    ) {
        validateCoordinate("origin", request.origin());
        if (request.destination() == null && request.destinationId() == null) {
            throw LocatorException.badRequest(
                    "NAVIGATION_MISSING_DESTINATION",
                    "Either destination coordinate or destinationId must be provided"
            );
        }
        if (request.destination() != null) {
            validateCoordinate("destination", request.destination());
        }

        TravelProfile profile = request.profile() != null ? request.profile() : TravelProfile.TWO_WHEELER;

        ResolvedTarget resolved = resolveTarget(
                request.destination(),
                request.destinationId(),
                request.targetEntranceId(),
                request.targetHandoverPointId(),
                bearerToken
        );

        return calculateAndPersistRoute(
                principal.userId(),
                request.deliveryId(),
                request.destinationId(),
                resolved,
                request.origin(),
                profile,
                request.includeAlternatives(),
                null,
                null
        );
    }

    @Transactional(readOnly = true)
    public RouteResponse getRouteById(UUID routeId) {
        return getRouteById(null, routeId, null);
    }

    @Transactional(readOnly = true)
    public RouteResponse getRouteById(LocatorUserPrincipal principal, UUID routeId) {
        return getRouteById(principal, routeId, null);
    }

    @Transactional(readOnly = true)
    public RouteResponse getRouteById(LocatorUserPrincipal principal, UUID routeId, String bearerToken) {
        if (principal != null && !principal.isAdmin() && !principal.isCustomer()) {
            NavigationRouteEntity entity = routeRepository.findById(routeId)
                    .orElseThrow(() -> LocatorException.notFound("NAVIGATION_ROUTE_NOT_FOUND", "Route not found: " + routeId));
            ensureCanAccessRoute(principal, entity.getPartnerId());
            return toResponse(entity);
        }
        RouteResponse response = routeCache.getRoute(routeId)
                .orElseGet(() -> routeRepository.findById(routeId)
                        .map(this::toResponse)
                        .orElseThrow(() -> LocatorException.notFound(
                                "NAVIGATION_ROUTE_NOT_FOUND",
                                "Route not found: " + routeId
                        )));
        verifyCustomerDeliveryOwnershipIfConfigured(principal, response.deliveryId(), bearerToken);
        return response;
    }

    @Transactional(readOnly = true)
    public RouteResponse getActiveDeliveryRoute(UUID deliveryId) {
        return getActiveDeliveryRoute(null, deliveryId, null);
    }

    @Transactional(readOnly = true)
    public RouteResponse getActiveDeliveryRoute(LocatorUserPrincipal principal, UUID deliveryId) {
        return getActiveDeliveryRoute(principal, deliveryId, null);
    }

    @Transactional(readOnly = true)
    public RouteResponse getActiveDeliveryRoute(LocatorUserPrincipal principal, UUID deliveryId, String bearerToken) {
        if (principal != null && !principal.isAdmin() && !principal.isCustomer()) {
            NavigationRouteEntity entity = routeRepository.findTopByDeliveryIdAndActiveTrueOrderByCreatedAtDesc(deliveryId)
                    .orElseThrow(() -> LocatorException.notFound("NAVIGATION_ACTIVE_ROUTE_NOT_FOUND", "No active route found for delivery: " + deliveryId));
            ensureCanAccessRoute(principal, entity.getPartnerId());
            return toResponse(entity);
        }
        verifyCustomerDeliveryOwnershipIfConfigured(principal, deliveryId, bearerToken);
        return routeCache.getActiveDeliveryRoute(deliveryId)
                .orElseGet(() -> routeRepository.findTopByDeliveryIdAndActiveTrueOrderByCreatedAtDesc(deliveryId)
                        .map(this::toResponse)
                        .orElseThrow(() -> LocatorException.notFound(
                                "NAVIGATION_ACTIVE_ROUTE_NOT_FOUND",
                                "No active route found for delivery: " + deliveryId
                        )));
    }

    private void verifyCustomerDeliveryOwnershipIfConfigured(
            LocatorUserPrincipal principal,
            UUID deliveryId,
            String bearerToken
    ) {
        if (deliveryOwnershipClient != null && principal != null && principal.isCustomer() && !principal.isAdmin()) {
            deliveryOwnershipClient.assertCustomerOwnsDelivery(deliveryId, principal.userId(), bearerToken);
        }
    }

    @Transactional
    public RouteResponse recalculateRoute(
            LocatorUserPrincipal principal,
            UUID routeId,
            RecalculateRouteRequest request,
            String bearerToken
    ) {
        validateCoordinate("currentLocation", request.currentLocation());
        NavigationRouteEntity previous = routeRepository.findById(routeId)
                .orElseThrow(() -> LocatorException.notFound(
                        "NAVIGATION_ROUTE_NOT_FOUND",
                        "Route not found: " + routeId
                ));
        ensureCanAccessRoute(principal, previous.getPartnerId());

        UUID targetEntranceId = request.targetEntranceId() != null
                ? request.targetEntranceId()
                : previous.getTargetEntranceId();
        UUID targetHandoverId = request.targetHandoverPointId() != null
                ? request.targetHandoverPointId()
                : previous.getTargetHandoverPointId();

        CoordinateDto fallbackCoord = new CoordinateDto(
                previous.getDestinationLatitude(),
                previous.getDestinationLongitude(),
                null
        );

        ResolvedTarget resolved = resolveTarget(
                fallbackCoord,
                previous.getDestinationId(),
                targetEntranceId,
                targetHandoverId,
                bearerToken
        );

        String reason = request.reason() != null && !request.reason().isBlank()
                ? request.reason().trim()
                : "Off-route or target recalculation";

        return calculateAndPersistRoute(
                principal.userId(),
                previous.getDeliveryId(),
                previous.getDestinationId(),
                resolved,
                request.currentLocation(),
                previous.getProfile(),
                request.includeAlternatives(),
                previous.getId(),
                reason
        );
    }

    private RouteResponse calculateAndPersistRoute(
            UUID partnerId,
            UUID deliveryId,
            UUID destinationId,
            ResolvedTarget resolved,
            CoordinateDto origin,
            TravelProfile profile,
            boolean includeAlternatives,
            UUID recalculatedFromRouteId,
            String recalculationReason
    ) {
        NavigationProvider provider = providerRegistry.resolveActiveProvider();
        NavigationProvider.ProviderRouteResult routed = provider.calculateRoute(
                new NavigationProvider.ProviderRouteRequest(
                        origin,
                        resolved.destinationCoordinate(),
                        profile,
                        includeAlternatives
                )
        );

        List<String> instructions = new ArrayList<>();
        for (ManeuverStepDto step : routed.steps()) {
            instructions.add(step.instruction());
        }
        LastFiftyMetersGuidanceDto guidance = resolved.guidance();
        if (guidance != null) {
            if (guidance.entranceName() != null) {
                instructions.add("Approach entrance: " + guidance.entranceName());
            }
            if (guidance.handoverPointName() != null) {
                instructions.add("Proceed to handover point: " + guidance.handoverPointName());
            }
            if (guidance.handoverInstructions() != null) {
                instructions.add(guidance.handoverInstructions());
            }
            if (guidance.accessPathInstructions() != null) {
                instructions.addAll(guidance.accessPathInstructions());
            }
        }

        routeRepository.deactivateActiveRoutesForDelivery(deliveryId);

        UUID routeId = UUID.randomUUID();
        NavigationRouteEntity entity = new NavigationRouteEntity(
                routeId,
                deliveryId,
                partnerId,
                destinationId,
                resolved.targetEntranceId(),
                resolved.targetHandoverPointId(),
                routed.provider(),
                profile,
                origin.latitude(),
                origin.longitude(),
                resolved.destinationCoordinate().latitude(),
                resolved.destinationCoordinate().longitude(),
                routed.distanceMeters(),
                routed.durationSeconds(),
                routed.encodedPolyline(),
                toJson(routed.steps()),
                toJson(instructions),
                toJson(routed.alternatives()),
                guidance != null ? toJson(guidance) : null,
                recalculatedFromRouteId,
                recalculationReason
        );
        NavigationRouteEntity saved = routeRepository.save(entity);

        RouteResponse response = toResponse(saved);
        routeCache.cacheRoute(response);

        outboxWriter.enqueue(
                "NavigationRoute",
                saved.getId(),
                "RouteGenerated",
                1,
                routeGeneratedTopic,
                new RouteGeneratedPayload(
                        saved.getId(),
                        saved.getDeliveryId(),
                        saved.getTargetEntranceId(),
                        saved.getTargetHandoverPointId(),
                        saved.getProvider(),
                        saved.getDistanceMeters(),
                        saved.getDurationSeconds(),
                        Instant.now()
                )
        );

        return response;
    }

    private record ResolvedTarget(
            CoordinateDto destinationCoordinate,
            UUID targetEntranceId,
            UUID targetHandoverPointId,
            LastFiftyMetersGuidanceDto guidance
    ) {}

    private ResolvedTarget resolveTarget(
            CoordinateDto explicitDestination,
            UUID destinationId,
            UUID requestedEntranceId,
            UUID requestedHandoverId,
            String bearerToken
    ) {
        Optional<DestinationLookupClient.DestinationDetails> destOpt =
                destinationLookupClient.fetchDestination(destinationId, bearerToken);

        UUID buildingId = destOpt.map(DestinationLookupClient.DestinationDetails::buildingId).orElse(null);
        UUID effectiveEntranceId = requestedEntranceId != null
                ? requestedEntranceId
                : destOpt.map(DestinationLookupClient.DestinationDetails::preferredEntranceId).orElse(null);
        UUID effectiveHandoverId = requestedHandoverId != null
                ? requestedHandoverId
                : destOpt.map(DestinationLookupClient.DestinationDetails::preferredHandoverPointId).orElse(null);

        CoordinateDto baseCoord = explicitDestination != null
                ? explicitDestination
                : destOpt.map(DestinationLookupClient.DestinationDetails::coordinate).orElse(null);

        Optional<GeospatialLookupClient.EntranceResolution> entranceOpt =
                geospatialLookupClient.resolveEntrance(effectiveEntranceId, buildingId, bearerToken);
        if (buildingId == null && entranceOpt.isPresent()) {
            buildingId = entranceOpt.get().buildingId();
        }

        Optional<GeospatialLookupClient.HandoverResolution> handoverOpt =
                geospatialLookupClient.resolveHandoverPoint(effectiveHandoverId, buildingId, baseCoord, bearerToken);

        CoordinateDto finalCoord = handoverOpt.map(GeospatialLookupClient.HandoverResolution::coordinate)
                .or(() -> entranceOpt.map(GeospatialLookupClient.EntranceResolution::coordinate))
                .orElse(baseCoord);

        if (finalCoord == null) {
            throw LocatorException.notFound(
                    "NAVIGATION_TARGET_UNRESOLVED",
                    "Unable to resolve destination, entrance, or handover point coordinates"
            );
        }
        validateCoordinate("destination", finalCoord);

        List<String> accessPaths = geospatialLookupClient.fetchAccessPathInstructions(buildingId, bearerToken);
        LastFiftyMetersGuidanceDto guidance = buildGuidance(destOpt.orElse(null), entranceOpt.orElse(null), handoverOpt.orElse(null), accessPaths);

        return new ResolvedTarget(finalCoord, effectiveEntranceId, effectiveHandoverId, guidance);
    }

    private LastFiftyMetersGuidanceDto buildGuidance(
            DestinationLookupClient.DestinationDetails dest,
            GeospatialLookupClient.EntranceResolution entrance,
            GeospatialLookupClient.HandoverResolution handover,
            List<String> accessPaths
    ) {
        if (dest == null && entrance == null && handover == null && (accessPaths == null || accessPaths.isEmpty())) {
            return null;
        }
        return new LastFiftyMetersGuidanceDto(
                dest != null ? dest.buildingName() : null,
                dest != null ? dest.tower() : null,
                dest != null ? dest.floor() : null,
                dest != null ? dest.flatNumber() : null,
                entrance != null ? entrance.name() : null,
                entrance != null ? entrance.verificationStatus() : null,
                handover != null ? handover.name() : null,
                handover != null ? handover.navigationInstructions() : null,
                accessPaths != null ? accessPaths : List.of(),
                dest != null ? dest.landmarkNotes() : null
        );
    }

    private static void ensureCanAccessRoute(LocatorUserPrincipal principal, UUID routePartnerId) {
        if (principal == null || principal.isAdmin() || principal.isCustomer()) {
            return;
        }
        if (routePartnerId != null && !routePartnerId.equals(principal.userId())) {
            throw LocatorException.forbidden("NAVIGATION_FORBIDDEN", "Cannot access or modify another delivery partner's route");
        }
    }

    private void validateCoordinate(String fieldName, CoordinateDto coord) {
        if (coord == null || coord.latitude() == null || coord.longitude() == null) {
            throw LocatorException.badRequest("NAVIGATION_INVALID_COORDINATE", fieldName + " latitude and longitude are required");
        }
        double lat = coord.latitude();
        double lon = coord.longitude();
        if (!Double.isFinite(lat) || lat < -90.0 || lat > 90.0
                || !Double.isFinite(lon) || lon < -180.0 || lon > 180.0) {
            throw LocatorException.badRequest("NAVIGATION_INVALID_COORDINATE", fieldName + " coordinates out of WGS-84 bounds");
        }
    }

    private RouteResponse toResponse(NavigationRouteEntity entity) {
        return new RouteResponse(
                entity.getId(),
                entity.getDeliveryId(),
                entity.getDestinationId(),
                entity.getTargetEntranceId(),
                entity.getTargetHandoverPointId(),
                entity.getProvider(),
                entity.getProfile(),
                new CoordinateDto(entity.getOriginLatitude(), entity.getOriginLongitude(), null),
                new CoordinateDto(entity.getDestinationLatitude(), entity.getDestinationLongitude(), null),
                entity.getDistanceMeters(),
                entity.getDurationSeconds(),
                entity.getEncodedPolyline(),
                fromJson(entity.getInstructionsJson(), INSTRUCTIONS_TYPE, List.of()),
                fromJson(entity.getStepsJson(), STEPS_TYPE, List.of()),
                fromJson(entity.getAlternativesJson(), ALTS_TYPE, List.of()),
                entity.getLast50mGuidanceJson() != null
                        ? fromJson(entity.getLast50mGuidanceJson(), new TypeReference<LastFiftyMetersGuidanceDto>() {}, null)
                        : null,
                entity.isActive(),
                entity.getRecalculatedFromRouteId(),
                entity.getRecalculationReason(),
                entity.getCreatedAt()
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize navigation JSON field", ex);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> type, T fallback) {
        if (json == null || json.isBlank()) {
            return fallback;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            return fallback;
        }
    }
}
