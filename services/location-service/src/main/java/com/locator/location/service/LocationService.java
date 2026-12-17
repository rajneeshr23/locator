package com.locator.location.service;

import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.location.cache.RedisLocationStore;
import com.locator.location.clients.DeliveryOwnershipClient;
import com.locator.location.clients.GeospatialCorridorClient;
import com.locator.location.config.LocationProperties;
import com.locator.location.domain.entity.LocationSampleEntity;
import com.locator.location.domain.event.DeliveryPartnerLocationUpdatedPayload;
import com.locator.location.dto.CoordinateDto;
import com.locator.location.dto.CorridorSegmentDto;
import com.locator.location.dto.request.LocationObservationInput;
import com.locator.location.dto.request.LocationUpdateBatchRequest;
import com.locator.location.dto.response.LocationEstimateResponse;
import com.locator.location.estimation.GeoMath;
import com.locator.location.estimation.LocationEstimationPipeline;
import com.locator.location.estimation.PartnerLocationState;
import com.locator.location.messaging.OutboxWriter;
import com.locator.location.repository.LocationSampleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class LocationService {

    private final LocationEstimationPipeline estimationPipeline;
    private final RedisLocationStore redisLocationStore;
    private final LocationSampleRepository locationSampleRepository;
    private final GeospatialCorridorClient geospatialCorridorClient;
    private final DeliveryOwnershipClient deliveryOwnershipClient;
    private final OutboxWriter outboxWriter;
    private final LocationProperties properties;

    @Value("${locator.kafka.topics.partner-location-updated:locator.location.partner-updated.v1}")
    private String partnerLocationUpdatedTopic;

    public LocationService(
            LocationEstimationPipeline estimationPipeline,
            RedisLocationStore redisLocationStore,
            LocationSampleRepository locationSampleRepository,
            GeospatialCorridorClient geospatialCorridorClient,
            OutboxWriter outboxWriter,
            LocationProperties properties
    ) {
        this(
                estimationPipeline,
                redisLocationStore,
                locationSampleRepository,
                geospatialCorridorClient,
                null,
                outboxWriter,
                properties
        );
    }

    @Autowired
    public LocationService(
            LocationEstimationPipeline estimationPipeline,
            RedisLocationStore redisLocationStore,
            LocationSampleRepository locationSampleRepository,
            GeospatialCorridorClient geospatialCorridorClient,
            DeliveryOwnershipClient deliveryOwnershipClient,
            OutboxWriter outboxWriter,
            LocationProperties properties
    ) {
        this.estimationPipeline = estimationPipeline;
        this.redisLocationStore = redisLocationStore;
        this.locationSampleRepository = locationSampleRepository;
        this.geospatialCorridorClient = geospatialCorridorClient;
        this.deliveryOwnershipClient = deliveryOwnershipClient;
        this.outboxWriter = outboxWriter;
        this.properties = properties;
    }

    @Transactional
    public LocationEstimateResponse ingestBatch(LocatorUserPrincipal principal, LocationUpdateBatchRequest request) {
        UUID partnerId = resolvePartnerId(principal, request.partnerId());
        List<LocationObservationInput> sorted = request.observations().stream()
                .sorted(Comparator.comparing(LocationObservationInput::recordedAt))
                .toList();

        PartnerLocationState current = redisLocationStore.getPartnerLatest(partnerId).orElse(null);
        LocationObservationInput first = sorted.getFirst();
        List<CorridorSegmentDto> corridors = combineCorridorHints(
                request.corridorSegments(),
                first.coordinate().latitude(),
                first.coordinate().longitude()
        );

        Instant now = Instant.now();
        boolean sampledAny = false;

        for (LocationObservationInput observation : sorted) {
            PartnerLocationState next = estimationPipeline.processObservation(
                    request.deliveryId(),
                    partnerId,
                    observation,
                    current,
                    corridors,
                    now
            );

            boolean shouldSample = shouldPersistSample(next);
            if (shouldSample) {
                locationSampleRepository.save(new LocationSampleEntity(
                        UUID.randomUUID(),
                        next.deliveryId(),
                        next.partnerId(),
                        next.rawLatitude(),
                        next.rawLongitude(),
                        next.estimatedLatitude(),
                        next.estimatedLongitude(),
                        next.estimatedAccuracyMeters(),
                        next.speedMps(),
                        next.bearingDegrees(),
                        next.confidenceScore(),
                        next.source(),
                        next.estimationMode(),
                        next.recordedAt()
                ));
                next = markSampled(next);
                sampledAny = true;
            }
            current = next;
        }

        if (current == null) {
            throw LocatorException.badRequest("LOCATION_EMPTY_BATCH", "No observations processed");
        }

        redisLocationStore.saveLiveState(current);
        outboxWriter.enqueue(
                "DeliveryLocation",
                current.deliveryId(),
                "DeliveryPartnerLocationUpdated",
                1,
                partnerLocationUpdatedTopic,
                new DeliveryPartnerLocationUpdatedPayload(
                        current.deliveryId(),
                        current.partnerId(),
                        current.estimatedLatitude(),
                        current.estimatedLongitude(),
                        current.estimatedAccuracyMeters(),
                        current.confidenceScore(),
                        current.speedMps(),
                        current.bearingDegrees(),
                        current.source(),
                        current.recordedAt()
                )
        );

        return toResponse(current, sampledAny);
    }

    @Transactional(readOnly = true)
    public LocationEstimateResponse getLatestPartnerLocation(LocatorUserPrincipal principal, UUID partnerId) {
        if (!principal.isAdmin() && !principal.userId().equals(partnerId) && !principal.isCustomer()) {
            throw LocatorException.forbidden("LOCATION_FORBIDDEN", "Not permitted to query this partner location");
        }
        return redisLocationStore.getPartnerLatest(partnerId)
                .map(state -> toResponse(state, false))
                .orElseGet(() -> locationSampleRepository.findTop50ByPartnerIdOrderByRecordedAtDesc(partnerId)
                        .stream()
                        .findFirst()
                        .map(this::entityToResponse)
                        .orElseThrow(() -> LocatorException.notFound(
                                "LOCATION_NOT_FOUND",
                                "No recent location found for partner " + partnerId
                        )));
    }

    @Transactional(readOnly = true)
    public LocationEstimateResponse getLiveDeliveryLocation(LocatorUserPrincipal principal, UUID deliveryId) {
        return getLiveDeliveryLocation(principal, deliveryId, null);
    }

    @Transactional(readOnly = true)
    public LocationEstimateResponse getLiveDeliveryLocation(
            LocatorUserPrincipal principal,
            UUID deliveryId,
            String bearerToken
    ) {
        verifyCustomerDeliveryOwnershipIfConfigured(principal, deliveryId, bearerToken);
        LocationEstimateResponse estimate = redisLocationStore.getDeliveryLive(deliveryId)
                .map(state -> toResponse(state, false))
                .orElseGet(() -> locationSampleRepository.findTop50ByDeliveryIdOrderByRecordedAtDesc(deliveryId)
                        .stream()
                        .findFirst()
                        .map(this::entityToResponse)
                        .orElseThrow(() -> LocatorException.notFound(
                                "LOCATION_NOT_FOUND",
                                "No recent live location found for delivery " + deliveryId
                        )));
        ensureCanReadDeliveryLocation(principal, estimate.deliveryPartnerId());
        return estimate;
    }

    @Transactional(readOnly = true)
    public List<LocationEstimateResponse> getSampledHistory(LocatorUserPrincipal principal, UUID deliveryId) {
        return getSampledHistory(principal, deliveryId, null);
    }

    @Transactional(readOnly = true)
    public List<LocationEstimateResponse> getSampledHistory(
            LocatorUserPrincipal principal,
            UUID deliveryId,
            String bearerToken
    ) {
        verifyCustomerDeliveryOwnershipIfConfigured(principal, deliveryId, bearerToken);
        List<LocationEstimateResponse> history = locationSampleRepository.findTop50ByDeliveryIdOrderByRecordedAtDesc(deliveryId)
                .stream()
                .map(this::entityToResponse)
                .toList();
        if (!history.isEmpty()) {
            ensureCanReadDeliveryLocation(principal, history.get(0).deliveryPartnerId());
        }
        return history;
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

    private static void ensureCanReadDeliveryLocation(LocatorUserPrincipal principal, UUID deliveryPartnerId) {
        if (principal == null || principal.isAdmin() || principal.isCustomer()) {
            return;
        }
        if (deliveryPartnerId != null && !deliveryPartnerId.equals(principal.userId())) {
            throw LocatorException.forbidden("LOCATION_FORBIDDEN", "Cannot view live location for another delivery partner");
        }
    }

    private UUID resolvePartnerId(LocatorUserPrincipal principal, UUID requestedPartnerId) {
        if (requestedPartnerId == null || requestedPartnerId.equals(principal.userId())) {
            return principal.userId();
        }
        if (principal.isAdmin()) {
            return requestedPartnerId;
        }
        throw LocatorException.forbidden("LOCATION_FORBIDDEN", "Cannot submit locations for another delivery partner");
    }

    private List<CorridorSegmentDto> combineCorridorHints(
            List<CorridorSegmentDto> requestSegments,
            double latitude,
            double longitude
    ) {
        List<CorridorSegmentDto> combined = new ArrayList<>();
        if (requestSegments != null) {
            combined.addAll(requestSegments);
        }
        combined.addAll(geospatialCorridorClient.findNearbyCorridorSegments(
                latitude,
                longitude,
                (int) Math.ceil(properties.snapRadiusMeters() * 2.0)
        ));
        return combined;
    }

    private boolean shouldPersistSample(PartnerLocationState state) {
        if (state.lastSampledAt() == null || state.lastSampledLat() == null || state.lastSampledLon() == null) {
            return true;
        }
        if (state.estimationMode() != state.lastSampledMode()) {
            return true;
        }
        long elapsedSeconds = Math.abs(Duration.between(state.lastSampledAt(), state.recordedAt()).getSeconds());
        if (elapsedSeconds >= properties.historySampleMinIntervalSeconds()) {
            return true;
        }
        double distanceMeters = GeoMath.haversineMeters(
                state.lastSampledLat(),
                state.lastSampledLon(),
                state.estimatedLatitude(),
                state.estimatedLongitude()
        );
        return distanceMeters >= properties.historySampleMinDistanceMeters();
    }

    private PartnerLocationState markSampled(PartnerLocationState state) {
        return new PartnerLocationState(
                state.deliveryId(),
                state.partnerId(),
                state.rawLatitude(),
                state.rawLongitude(),
                state.rawAccuracyMeters(),
                state.estimatedLatitude(),
                state.estimatedLongitude(),
                state.estimatedAccuracyMeters(),
                state.varianceNorthM2(),
                state.varianceEastM2(),
                state.velocityNorthMps(),
                state.velocityEastMps(),
                state.speedMps(),
                state.bearingDegrees(),
                state.confidenceScore(),
                state.source(),
                state.estimationMode(),
                state.poorAccuracy(),
                state.deadReckoningStartedAt(),
                state.lastGnssRecordedAt(),
                state.recordedAt(),
                state.estimatedLatitude(),
                state.estimatedLongitude(),
                state.estimationMode(),
                state.recordedAt(),
                state.updatedAt(),
                state.estimationNote()
        );
    }

    private LocationEstimateResponse toResponse(PartnerLocationState state, boolean sampled) {
        return new LocationEstimateResponse(
                state.deliveryId(),
                state.partnerId(),
                new CoordinateDto(state.rawLatitude(), state.rawLongitude(), state.rawAccuracyMeters()),
                new CoordinateDto(state.estimatedLatitude(), state.estimatedLongitude(), state.estimatedAccuracyMeters()),
                state.confidenceScore(),
                state.source(),
                state.estimationMode(),
                state.speedMps(),
                state.bearingDegrees(),
                state.poorAccuracy(),
                sampled,
                state.estimationNote(),
                state.recordedAt(),
                state.updatedAt()
        );
    }

    private LocationEstimateResponse entityToResponse(LocationSampleEntity entity) {
        return new LocationEstimateResponse(
                entity.getDeliveryId(),
                entity.getPartnerId(),
                new CoordinateDto(entity.getRawLatitude(), entity.getRawLongitude(), entity.getAccuracyMeters()),
                new CoordinateDto(entity.getEstimatedLatitude(), entity.getEstimatedLongitude(), entity.getAccuracyMeters()),
                entity.getConfidenceScore(),
                entity.getSource(),
                entity.getEstimationMode(),
                entity.getSpeedMps(),
                entity.getBearingDegrees(),
                entity.getAccuracyMeters() > properties.poorAccuracyThresholdMeters(),
                true,
                "Loaded from sampled PostgreSQL history",
                entity.getRecordedAt(),
                entity.getCreatedAt()
        );
    }
}
