package com.locator.geospatial.service;

import com.locator.common.domain.VerificationStatus;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.geospatial.domain.entity.AccessPathEntity;
import com.locator.geospatial.domain.entity.BuildingEntity;
import com.locator.geospatial.domain.entity.LandmarkEntity;
import com.locator.geospatial.dto.request.BuildingUpsertRequest;
import com.locator.geospatial.dto.request.CreateAccessPathRequest;
import com.locator.geospatial.dto.request.CreateLandmarkRequest;
import com.locator.geospatial.dto.request.GeofenceCheckRequest;
import com.locator.geospatial.dto.response.AccessPathResponse;
import com.locator.geospatial.dto.response.BuildingDetailsResponse;
import com.locator.geospatial.dto.response.BuildingResponse;
import com.locator.geospatial.dto.response.GeofenceCheckResponse;
import com.locator.geospatial.dto.response.LandmarkResponse;
import com.locator.geospatial.mapper.GeometryConverter;
import com.locator.geospatial.mapper.GeospatialMapper;
import com.locator.geospatial.repository.AccessPathRepository;
import com.locator.geospatial.repository.BuildingRepository;
import com.locator.geospatial.repository.EntranceRepository;
import com.locator.geospatial.repository.HandoverPointRepository;
import com.locator.geospatial.repository.LandmarkRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class BuildingService {

    private static final double DEFAULT_GEOFENCE_RADIUS = 50.0;

    private final BuildingRepository buildingRepository;
    private final EntranceRepository entranceRepository;
    private final HandoverPointRepository handoverPointRepository;
    private final LandmarkRepository landmarkRepository;
    private final AccessPathRepository accessPathRepository;
    private final GeometryConverter geometryConverter;
    private final GeospatialMapper mapper;

    public BuildingService(
            BuildingRepository buildingRepository,
            EntranceRepository entranceRepository,
            HandoverPointRepository handoverPointRepository,
            LandmarkRepository landmarkRepository,
            AccessPathRepository accessPathRepository,
            GeometryConverter geometryConverter,
            GeospatialMapper mapper
    ) {
        this.buildingRepository = buildingRepository;
        this.entranceRepository = entranceRepository;
        this.handoverPointRepository = handoverPointRepository;
        this.landmarkRepository = landmarkRepository;
        this.accessPathRepository = accessPathRepository;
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
        BuildingEntity entity = requireBuilding(buildingId);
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
        return mapper.toBuildingResponse(requireBuilding(buildingId));
    }

    @Transactional(readOnly = true)
    public BuildingDetailsResponse getBuildingDetails(UUID buildingId) {
        BuildingEntity building = requireBuilding(buildingId);
        return new BuildingDetailsResponse(
                mapper.toBuildingResponse(building),
                entranceRepository.findByBuildingIdOrderByNameAsc(buildingId).stream().map(e -> mapper.toEntranceResponse(e, null)).toList(),
                handoverPointRepository.findByBuildingIdOrderByNameAsc(buildingId).stream().map(h -> mapper.toHandoverPointResponse(h, null)).toList(),
                landmarkRepository.findByBuildingIdOrderByNameAsc(buildingId).stream().map(mapper::toLandmarkResponse).toList(),
                accessPathRepository.findByBuildingIdOrderByCreatedAtAsc(buildingId).stream().map(mapper::toAccessPathResponse).toList()
        );
    }

    @Transactional
    public LandmarkResponse createLandmark(CreateLandmarkRequest request) {
        requireBuilding(request.buildingId());
        String desc = (request.description() == null || request.description().isBlank()) ? null : request.description().trim();
        LandmarkEntity entity = new LandmarkEntity(
                UUID.randomUUID(), request.buildingId(), request.name().trim(),
                request.landmarkType().trim().toUpperCase(), desc,
                geometryConverter.toPoint(request.coordinate()));
        entity.setVerificationStatus(VerificationStatus.UNVERIFIED);
        return mapper.toLandmarkResponse(landmarkRepository.saveAndFlush(entity));
    }

    @Transactional(readOnly = true)
    public List<LandmarkResponse> getBuildingLandmarks(UUID buildingId) {
        requireBuilding(buildingId);
        return landmarkRepository.findByBuildingIdOrderByNameAsc(buildingId)
                .stream().map(mapper::toLandmarkResponse).toList();
    }

    @Transactional
    public AccessPathResponse createAccessPath(CreateAccessPathRequest request) {
        requireBuilding(request.buildingId());
        AccessPathEntity entity = new AccessPathEntity(
                UUID.randomUUID(), request.buildingId(), request.sourceNodeId(), request.destinationNodeId(),
                geometryConverter.toLineString(request.waypoints()), request.pathType(), request.accessibilityMetadata());
        entity.setVerificationStatus(VerificationStatus.UNVERIFIED);
        return mapper.toAccessPathResponse(accessPathRepository.saveAndFlush(entity));
    }

    @Transactional(readOnly = true)
    public List<AccessPathResponse> getBuildingAccessPaths(UUID buildingId) {
        requireBuilding(buildingId);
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

    public BuildingEntity requireBuilding(UUID buildingId) {
        return buildingRepository.findById(buildingId)
                .orElseThrow(() -> LocatorException.notFound("BUILDING_NOT_FOUND", "Building was not found"));
    }
}
