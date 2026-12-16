package com.locator.geospatial.service;

import com.locator.common.domain.VerificationStatus;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.geospatial.domain.entity.EntranceEntity;
import com.locator.geospatial.domain.entity.HandoverPointEntity;
import com.locator.geospatial.dto.request.EntranceUpsertRequest;
import com.locator.geospatial.dto.request.HandoverPointUpsertRequest;
import com.locator.geospatial.dto.response.EntranceResponse;
import com.locator.geospatial.dto.response.HandoverPointResponse;
import com.locator.geospatial.mapper.GeometryConverter;
import com.locator.geospatial.mapper.GeospatialMapper;
import com.locator.geospatial.repository.EntranceRepository;
import com.locator.geospatial.repository.HandoverPointRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class EntranceAndHandoverService {

    private static final double DEFAULT_CONFIDENCE = 0.5;
    private static final int MIN_RADIUS_METERS = 10;
    private static final int MAX_RADIUS_METERS = 5000;

    private final BuildingService buildingService;
    private final EntranceRepository entranceRepository;
    private final HandoverPointRepository handoverPointRepository;
    private final GeometryConverter geometryConverter;
    private final GeospatialMapper mapper;

    public EntranceAndHandoverService(
            BuildingService buildingService,
            EntranceRepository entranceRepository,
            HandoverPointRepository handoverPointRepository,
            GeometryConverter geometryConverter,
            GeospatialMapper mapper
    ) {
        this.buildingService = buildingService;
        this.entranceRepository = entranceRepository;
        this.handoverPointRepository = handoverPointRepository;
        this.geometryConverter = geometryConverter;
        this.mapper = mapper;
    }

    @Transactional
    public EntranceResponse createEntrance(EntranceUpsertRequest request) {
        buildingService.requireBuilding(request.buildingId());
        EntranceEntity entity = new EntranceEntity(
                UUID.randomUUID(), request.buildingId(), request.name().trim(), request.entranceType(),
                geometryConverter.toPoint(request.coordinate()), request.accessibilityMetadata(),
                request.accessRestrictions(), DEFAULT_CONFIDENCE);
        entity.setVerificationStatus(VerificationStatus.UNVERIFIED);
        return mapper.toEntranceResponse(entranceRepository.saveAndFlush(entity), null);
    }

    @Transactional
    public EntranceResponse updateEntrance(LocatorUserPrincipal principal, UUID entranceId, EntranceUpsertRequest request) {
        EntranceEntity entity = entranceRepository.findById(entranceId)
                .orElseThrow(() -> LocatorException.notFound("ENTRANCE_NOT_FOUND", "Entrance was not found"));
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
        EntranceEntity entity = entranceRepository.findById(entranceId)
                .orElseThrow(() -> LocatorException.notFound("ENTRANCE_NOT_FOUND", "Entrance was not found"));
        return mapper.toEntranceResponse(entity, null);
    }

    @Transactional(readOnly = true)
    public List<EntranceResponse> getBuildingEntrances(UUID buildingId) {
        buildingService.requireBuilding(buildingId);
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
        buildingService.requireBuilding(request.buildingId());
        String instructions = (request.navigationInstructions() == null || request.navigationInstructions().isBlank())
                ? null : request.navigationInstructions().trim();
        HandoverPointEntity entity = new HandoverPointEntity(
                UUID.randomUUID(), request.buildingId(), request.name().trim(), request.pointType(),
                geometryConverter.toPoint(request.coordinate()), request.accessibilityMetadata(),
                instructions, DEFAULT_CONFIDENCE);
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
        String instructions = (request.navigationInstructions() == null || request.navigationInstructions().isBlank())
                ? null : request.navigationInstructions().trim();
        entity.setNavigationInstructions(instructions);
        if (!principal.isAdmin() && entity.getVerificationStatus() == VerificationStatus.VERIFIED) {
            entity.setVerificationStatus(VerificationStatus.PENDING_REVIEW);
        }
        return mapper.toHandoverPointResponse(handoverPointRepository.saveAndFlush(entity), null);
    }

    @Transactional(readOnly = true)
    public List<HandoverPointResponse> getBuildingHandoverPoints(UUID buildingId) {
        buildingService.requireBuilding(buildingId);
        return handoverPointRepository.findByBuildingIdOrderByNameAsc(buildingId)
                .stream().map(h -> mapper.toHandoverPointResponse(h, null)).toList();
    }

    @Transactional(readOnly = true)
    public List<HandoverPointResponse> findNearbyHandoverPoints(double latitude, double longitude, int radiusMeters, int limit) {
        GeometryConverter.validateCoordinateBounds(latitude, longitude);
        return handoverPointRepository.findNearbyHandoverPoints(latitude, longitude, clampRadius(radiusMeters), Math.min(Math.max(limit, 1), 100))
                .stream().map(mapper::toHandoverPointResponse).toList();
    }

    private static int clampRadius(int radiusMeters) {
        if (radiusMeters < MIN_RADIUS_METERS || radiusMeters > MAX_RADIUS_METERS) {
            throw LocatorException.badRequest("INVALID_RADIUS",
                    "radiusMeters must be between " + MIN_RADIUS_METERS + " and " + MAX_RADIUS_METERS);
        }
        return radiusMeters;
    }
}
