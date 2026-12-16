package com.locator.geospatial.service;

import com.locator.common.domain.VerificationStatus;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.geospatial.domain.entity.AccessPathEntity;
import com.locator.geospatial.domain.entity.BuildingEntity;
import com.locator.geospatial.domain.entity.EntranceEntity;
import com.locator.geospatial.domain.entity.HandoverPointEntity;
import com.locator.geospatial.domain.entity.LandmarkEntity;
import com.locator.geospatial.domain.entity.LocationVerificationEntity;
import com.locator.geospatial.domain.model.GeospatialEntityType;
import com.locator.geospatial.dto.request.BuildingUpsertRequest;
import com.locator.geospatial.dto.request.CreateAccessPathRequest;
import com.locator.geospatial.dto.request.CreateLandmarkRequest;
import com.locator.geospatial.dto.request.EntranceUpsertRequest;
import com.locator.geospatial.dto.request.GeofenceCheckRequest;
import com.locator.geospatial.dto.request.HandoverPointUpsertRequest;
import com.locator.geospatial.dto.request.VerificationDecisionRequest;
import com.locator.geospatial.dto.response.AccessPathResponse;
import com.locator.geospatial.dto.response.BuildingDetailsResponse;
import com.locator.geospatial.dto.response.BuildingResponse;
import com.locator.geospatial.dto.response.EntranceResponse;
import com.locator.geospatial.dto.response.GeofenceCheckResponse;
import com.locator.geospatial.dto.response.HandoverPointResponse;
import com.locator.geospatial.dto.response.LandmarkResponse;
import com.locator.geospatial.dto.response.LocationVerificationResponse;
import com.locator.geospatial.mapper.GeometryConverter;
import com.locator.geospatial.mapper.GeospatialMapper;
import com.locator.geospatial.repository.AccessPathRepository;
import com.locator.geospatial.repository.BuildingRepository;
import com.locator.geospatial.repository.EntranceRepository;
import com.locator.geospatial.repository.HandoverPointRepository;
import com.locator.geospatial.repository.LandmarkRepository;
import com.locator.geospatial.repository.LocationVerificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class GeospatialService {

    private static final double DEFAULT_CONFIDENCE = 0.5;
    private static final int MIN_RADIUS_METERS = 10;
    private static final int MAX_RADIUS_METERS = 5000;
    private static final double DEFAULT_GEOFENCE_RADIUS = 50.0;

    private final BuildingRepository buildingRepository;
    private final EntranceRepository entranceRepository;
    private final HandoverPointRepository handoverPointRepository;
    private final LandmarkRepository landmarkRepository;
    private final AccessPathRepository accessPathRepository;
    private final LocationVerificationRepository verificationRepository;
    private final GeometryConverter geometryConverter;
    private final GeospatialMapper mapper;

    public GeospatialService(
            BuildingRepository buildingRepository,
            EntranceRepository entranceRepository,
            HandoverPointRepository handoverPointRepository,
            LandmarkRepository landmarkRepository,
            AccessPathRepository accessPathRepository,
            LocationVerificationRepository verificationRepository,
            GeometryConverter geometryConverter,
            GeospatialMapper mapper
    ) {
        this.buildingRepository = buildingRepository;
        this.entranceRepository = entranceRepository;
        this.handoverPointRepository = handoverPointRepository;
        this.landmarkRepository = landmarkRepository;
        this.accessPathRepository = accessPathRepository;
        this.verificationRepository = verificationRepository;
        this.geometryConverter = geometryConverter;
        this.mapper = mapper;
    }

    @Transactional
    public BuildingResponse createBuilding(BuildingUpsertRequest request) {
        BuildingEntity entity = new BuildingEntity(
                UUID.randomUUID(),
                request.name().trim(),
                request.address().trim(),
                request.category(),
                geometryConverter.toPoint(request.centroid()),
                geometryConverter.parseGeoJsonPolygon(request.boundaryPolygonGeoJson())
        );
        entity.setVerificationStatus(VerificationStatus.UNVERIFIED);
        return mapper.toBuildingResponse(buildingRepository.saveAndFlush(entity));
    }

    @Transactional
    public BuildingResponse updateBuilding(LocatorUserPrincipal principal, UUID buildingId, BuildingUpsertRequest request) {
        BuildingEntity entity = findBuildingOrThrow(buildingId);
        entity.setName(request.name().trim());
        entity.setAddress(request.address().trim());
        entity.setCategory(request.category());
        entity.setCentroid(geometryConverter.toPoint(request.centroid()));
        if (request.boundaryPolygonGeoJson() != null) {
            entity.setBoundary(geometryConverter.parseGeoJsonPolygon(request.boundaryPolygonGeoJson()));
        }
        if (!principal.isAdmin() && entity.getVerificationStatus() == VerificationStatus.VERIFIED) {
            entity.setVerificationStatus(VerificationStatus.PENDING_REVIEW);
        }
        return mapper.toBuildingResponse(buildingRepository.saveAndFlush(entity));
    }

    @Transactional(readOnly = true)
    public PageResponse<BuildingResponse> listBuildings(String query, int page, int size) {
        int p = Math.max(page, 0);
        int s = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(p, s, Sort.by(Sort.Direction.ASC, "name"));
        Page<BuildingEntity> result = (query != null && !query.isBlank())
                ? buildingRepository.findByNameContainingIgnoreCaseOrAddressContainingIgnoreCase(query.trim(), query.trim(), pageable)
                : buildingRepository.findAll(pageable);
        return PageResponse.of(result.getContent().stream().map(mapper::toBuildingResponse).toList(), p, s, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BuildingResponse getBuilding(UUID buildingId) {
        return mapper.toBuildingResponse(findBuildingOrThrow(buildingId));
    }

    @Transactional(readOnly = true)
    public BuildingDetailsResponse getBuildingDetails(UUID buildingId) {
        BuildingEntity building = findBuildingOrThrow(buildingId);
        return new BuildingDetailsResponse(
                mapper.toBuildingResponse(building),
                entranceRepository.findByBuildingIdOrderByNameAsc(buildingId).stream().map(e -> mapper.toEntranceResponse(e, null)).toList(),
                handoverPointRepository.findByBuildingIdOrderByNameAsc(buildingId).stream().map(h -> mapper.toHandoverPointResponse(h, null)).toList(),
                landmarkRepository.findByBuildingIdOrderByNameAsc(buildingId).stream().map(mapper::toLandmarkResponse).toList(),
                accessPathRepository.findByBuildingIdOrderByCreatedAtAsc(buildingId).stream().map(mapper::toAccessPathResponse).toList()
        );
    }

    @Transactional
    public EntranceResponse createEntrance(EntranceUpsertRequest request) {
        findBuildingOrThrow(request.buildingId());
        EntranceEntity entity = new EntranceEntity(
                UUID.randomUUID(), request.buildingId(), request.name().trim(), request.entranceType(),
                geometryConverter.toPoint(request.coordinate()), request.accessibilityMetadata(),
                request.accessRestrictions(), DEFAULT_CONFIDENCE);
        entity.setVerificationStatus(VerificationStatus.UNVERIFIED);
        return mapper.toEntranceResponse(entranceRepository.saveAndFlush(entity), null);
    }

    @Transactional
    public EntranceResponse updateEntrance(LocatorUserPrincipal principal, UUID entranceId, EntranceUpsertRequest request) {
        EntranceEntity entity = findEntranceOrThrow(entranceId);
        entity.setName(request.name().trim());
        entity.setEntranceType(request.entranceType());
        entity.setLocation(geometryConverter.toPoint(request.coordinate()));
        entity.setAccessibilityMetadata(request.accessibilityMetadata());
        entity.setAccessRestrictions(request.accessRestrictions());
        if (!principal.isAdmin() && entity.getVerificationStatus() == VerificationStatus.VERIFIED) {
            entity.setVerificationStatus(VerificationStatus.PENDING_REVIEW);
        }
        return mapper.toEntranceResponse(entranceRepository.saveAndFlush(entity), null);
    }

    @Transactional(readOnly = true)
    public EntranceResponse getEntrance(UUID entranceId) {
        return mapper.toEntranceResponse(findEntranceOrThrow(entranceId), null);
    }

    @Transactional(readOnly = true)
    public List<EntranceResponse> getBuildingEntrances(UUID buildingId) {
        findBuildingOrThrow(buildingId);
        return entranceRepository.findByBuildingIdOrderByNameAsc(buildingId)
                .stream().map(e -> mapper.toEntranceResponse(e, null)).toList();
    }

    @Transactional(readOnly = true)
    public List<EntranceResponse> findNearbyEntrances(double latitude, double longitude, int radiusMeters, int limit) {
        GeometryConverter.validateCoordinateBounds(latitude, longitude);
        return entranceRepository.findNearbyEntrances(latitude, longitude, clampRadius(radiusMeters), Math.min(Math.max(limit, 1), 100))
                .stream().map(mapper::toEntranceResponse).toList();
    }

    @Transactional
    public HandoverPointResponse createHandoverPoint(HandoverPointUpsertRequest request) {
        findBuildingOrThrow(request.buildingId());
        HandoverPointEntity entity = new HandoverPointEntity(
                UUID.randomUUID(), request.buildingId(), request.name().trim(), request.pointType(),
                geometryConverter.toPoint(request.coordinate()), request.accessibilityMetadata(),
                trimOrNull(request.navigationInstructions()), DEFAULT_CONFIDENCE);
        entity.setVerificationStatus(VerificationStatus.UNVERIFIED);
        return mapper.toHandoverPointResponse(handoverPointRepository.saveAndFlush(entity), null);
    }

    @Transactional
    public HandoverPointResponse updateHandoverPoint(LocatorUserPrincipal principal, UUID id, HandoverPointUpsertRequest request) {
        HandoverPointEntity entity = handoverPointRepository.findById(id)
                .orElseThrow(() -> LocatorException.notFound("HANDOVER_POINT_NOT_FOUND", "Handover point was not found"));
        entity.setName(request.name().trim());
        entity.setPointType(request.pointType());
        entity.setLocation(geometryConverter.toPoint(request.coordinate()));
        entity.setAccessibilityMetadata(request.accessibilityMetadata());
        entity.setNavigationInstructions(trimOrNull(request.navigationInstructions()));
        if (!principal.isAdmin() && entity.getVerificationStatus() == VerificationStatus.VERIFIED) {
            entity.setVerificationStatus(VerificationStatus.PENDING_REVIEW);
        }
        return mapper.toHandoverPointResponse(handoverPointRepository.saveAndFlush(entity), null);
    }

    @Transactional(readOnly = true)
    public List<HandoverPointResponse> getBuildingHandoverPoints(UUID buildingId) {
        findBuildingOrThrow(buildingId);
        return handoverPointRepository.findByBuildingIdOrderByNameAsc(buildingId)
                .stream().map(h -> mapper.toHandoverPointResponse(h, null)).toList();
    }

    @Transactional(readOnly = true)
    public List<HandoverPointResponse> findNearbyHandoverPoints(double latitude, double longitude, int radiusMeters, int limit) {
        GeometryConverter.validateCoordinateBounds(latitude, longitude);
        return handoverPointRepository.findNearbyHandoverPoints(latitude, longitude, clampRadius(radiusMeters), Math.min(Math.max(limit, 1), 100))
                .stream().map(mapper::toHandoverPointResponse).toList();
    }

    @Transactional
    public LandmarkResponse createLandmark(CreateLandmarkRequest request) {
        findBuildingOrThrow(request.buildingId());
        LandmarkEntity entity = new LandmarkEntity(
                UUID.randomUUID(), request.buildingId(), request.name().trim(),
                request.landmarkType().trim().toUpperCase(), trimOrNull(request.description()),
                geometryConverter.toPoint(request.coordinate()));
        entity.setVerificationStatus(VerificationStatus.UNVERIFIED);
        return mapper.toLandmarkResponse(landmarkRepository.saveAndFlush(entity));
    }

    @Transactional(readOnly = true)
    public List<LandmarkResponse> getBuildingLandmarks(UUID buildingId) {
        findBuildingOrThrow(buildingId);
        return landmarkRepository.findByBuildingIdOrderByNameAsc(buildingId)
                .stream().map(mapper::toLandmarkResponse).toList();
    }

    @Transactional
    public AccessPathResponse createAccessPath(CreateAccessPathRequest request) {
        findBuildingOrThrow(request.buildingId());
        AccessPathEntity entity = new AccessPathEntity(
                UUID.randomUUID(), request.buildingId(), request.sourceNodeId(), request.destinationNodeId(),
                geometryConverter.toLineString(request.waypoints()), request.pathType(), request.accessibilityMetadata());
        entity.setVerificationStatus(VerificationStatus.UNVERIFIED);
        return mapper.toAccessPathResponse(accessPathRepository.saveAndFlush(entity));
    }

    @Transactional(readOnly = true)
    public List<AccessPathResponse> getBuildingAccessPaths(UUID buildingId) {
        findBuildingOrThrow(buildingId);
        return accessPathRepository.findByBuildingIdOrderByCreatedAtAsc(buildingId)
                .stream().map(mapper::toAccessPathResponse).toList();
    }

    @Transactional(readOnly = true)
    public GeofenceCheckResponse checkGeofence(GeofenceCheckRequest request) {
        GeometryConverter.validateCoordinateBounds(request.coordinate().latitude(), request.coordinate().longitude());
        double radius = request.radiusMeters() == null ? DEFAULT_GEOFENCE_RADIUS : request.radiusMeters();
        var result = buildingRepository.evaluateGeofence(
                        request.buildingId(), request.coordinate().latitude(), request.coordinate().longitude())
                .orElseThrow(() -> LocatorException.notFound("BUILDING_NOT_FOUND", "Building was not found"));
        boolean inside = Boolean.TRUE.equals(result.getInsideBoundary());
        double distance = result.getDistanceMeters() == null ? 0.0 : Math.round(result.getDistanceMeters() * 100.0) / 100.0;
        return new GeofenceCheckResponse(inside, inside || distance <= radius, distance);
    }

    @Transactional
    public LocationVerificationResponse verifyLocation(LocatorUserPrincipal principal, VerificationDecisionRequest request) {
        if (!principal.isAdmin()) {
            throw LocatorException.forbidden("FORBIDDEN", "Only administrators can change verification status");
        }
        Instant now = Instant.now();
        VerificationStatus previous = applyVerification(request.entityType(), request.entityId(), request.status(), now);
        LocationVerificationEntity audit = new LocationVerificationEntity(
                UUID.randomUUID(), request.entityType(), request.entityId(), previous,
                request.status(), principal.userId(), request.reason().trim(), now);
        return mapper.toVerificationResponse(verificationRepository.saveAndFlush(audit));
    }

    @Transactional(readOnly = true)
    public List<LocationVerificationResponse> getVerificationHistory(GeospatialEntityType entityType, UUID entityId) {
        return verificationRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc(entityType, entityId)
                .stream().map(mapper::toVerificationResponse).toList();
    }

    private VerificationStatus applyVerification(GeospatialEntityType type, UUID id, VerificationStatus next, Instant now) {
        return switch (type) {
            case BUILDING -> {
                var b = findBuildingOrThrow(id);
                var prev = b.getVerificationStatus();
                b.setVerificationStatus(next);
                buildingRepository.save(b);
                yield prev;
            }
            case ENTRANCE -> {
                var e = findEntranceOrThrow(id);
                var prev = e.getVerificationStatus();
                e.setVerificationStatus(next);
                if (next == VerificationStatus.VERIFIED) e.setLastVerifiedAt(now);
                entranceRepository.save(e);
                yield prev;
            }
            case HANDOVER_POINT -> {
                var h = handoverPointRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("HANDOVER_POINT_NOT_FOUND", "Handover point was not found"));
                var prev = h.getVerificationStatus();
                h.setVerificationStatus(next);
                if (next == VerificationStatus.VERIFIED) h.setLastVerifiedAt(now);
                handoverPointRepository.save(h);
                yield prev;
            }
            case LANDMARK -> {
                var l = landmarkRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("LANDMARK_NOT_FOUND", "Landmark was not found"));
                var prev = l.getVerificationStatus();
                l.setVerificationStatus(next);
                landmarkRepository.save(l);
                yield prev;
            }
            case ACCESS_PATH -> {
                var p = accessPathRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("ACCESS_PATH_NOT_FOUND", "Access path was not found"));
                var prev = p.getVerificationStatus();
                p.setVerificationStatus(next);
                accessPathRepository.save(p);
                yield prev;
            }
        };
    }

    private BuildingEntity findBuildingOrThrow(UUID buildingId) {
        return buildingRepository.findById(buildingId)
                .orElseThrow(() -> LocatorException.notFound("BUILDING_NOT_FOUND", "Building was not found"));
    }

    private EntranceEntity findEntranceOrThrow(UUID entranceId) {
        return entranceRepository.findById(entranceId)
                .orElseThrow(() -> LocatorException.notFound("ENTRANCE_NOT_FOUND", "Entrance was not found"));
    }

    private static int clampRadius(int radiusMeters) {
        if (radiusMeters < MIN_RADIUS_METERS || radiusMeters > MAX_RADIUS_METERS) {
            throw LocatorException.badRequest("INVALID_RADIUS",
                    "radiusMeters must be between " + MIN_RADIUS_METERS + " and " + MAX_RADIUS_METERS);
        }
        return radiusMeters;
    }

    private static String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
