package com.locator.geospatial.service;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.geospatial.domain.entity.LocationVerificationEntity;
import com.locator.geospatial.domain.model.GeospatialEntityType;
import com.locator.geospatial.dto.request.VerificationDecisionRequest;
import com.locator.geospatial.dto.response.LocationVerificationResponse;
import com.locator.geospatial.mapper.GeometryConverter;
import com.locator.geospatial.mapper.GeospatialMapper;
import com.locator.geospatial.repository.AccessPathRepository;
import com.locator.geospatial.repository.BuildingRepository;
import com.locator.geospatial.repository.EntranceRepository;
import com.locator.geospatial.repository.HandoverPointRepository;
import com.locator.geospatial.repository.LandmarkRepository;
import com.locator.geospatial.repository.LocationVerificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class GeospatialVerificationService {

    private final BuildingRepository buildingRepository;
    private final EntranceRepository entranceRepository;
    private final HandoverPointRepository handoverPointRepository;
    private final LandmarkRepository landmarkRepository;
    private final AccessPathRepository accessPathRepository;
    private final LocationVerificationRepository verificationRepository;
    private final GeometryConverter geometryConverter;
    private final GeospatialMapper mapper;

    public GeospatialVerificationService(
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
    public LocationVerificationResponse verifyLocation(
            LocatorUserPrincipal principal,
            VerificationDecisionRequest request
    ) {
        if (!principal.isAdmin()) {
            throw LocatorException.forbidden("FORBIDDEN", "Only administrators can change verification status");
        }
        Instant now = Instant.now();
        VerificationStatus previous = applyDecision(request, now);

        LocationVerificationEntity audit = new LocationVerificationEntity(
                UUID.randomUUID(),
                request.entityType(),
                request.entityId(),
                previous,
                request.status(),
                principal.userId(),
                request.reason().trim(),
                now
        );
        return mapper.toVerificationResponse(verificationRepository.saveAndFlush(audit));
    }

    @Transactional(readOnly = true)
    public List<LocationVerificationResponse> getHistory(GeospatialEntityType entityType, UUID entityId) {
        return verificationRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc(entityType, entityId)
                .stream()
                .map(mapper::toVerificationResponse)
                .toList();
    }

    private VerificationStatus applyDecision(VerificationDecisionRequest request, Instant now) {
        GeospatialEntityType type = request.entityType();
        UUID id = request.entityId();
        VerificationStatus next = request.status();
        boolean hasCoordinates = request.proposedLatitude() != null && request.proposedLongitude() != null;
        String notes = request.proposedAccessNotes() != null && !request.proposedAccessNotes().isBlank()
                ? request.proposedAccessNotes().trim()
                : null;

        return switch (type) {
            case BUILDING -> {
                var b = buildingRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("BUILDING_NOT_FOUND", "Building was not found"));
                var prev = b.getVerificationStatus();
                b.setVerificationStatus(next);
                if (next == VerificationStatus.VERIFIED && hasCoordinates) {
                    b.setCentroid(geometryConverter.toPoint(new CoordinateDto(request.proposedLatitude(), request.proposedLongitude(), null)));
                }
                buildingRepository.save(b);
                yield prev;
            }
            case ENTRANCE -> {
                var e = entranceRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("ENTRANCE_NOT_FOUND", "Entrance was not found"));
                var prev = e.getVerificationStatus();
                e.setVerificationStatus(next);
                if (next == VerificationStatus.VERIFIED) {
                    e.setLastVerifiedAt(now);
                    if (hasCoordinates) {
                        e.setLocation(geometryConverter.toPoint(new CoordinateDto(request.proposedLatitude(), request.proposedLongitude(), null)));
                    }
                    if (notes != null) {
                        var meta = e.getAccessibilityMetadata() == null
                                ? new java.util.LinkedHashMap<String, Object>()
                                : new java.util.LinkedHashMap<>(e.getAccessibilityMetadata());
                        meta.put("verifiedAccessNotes", notes);
                        e.setAccessibilityMetadata(meta);
                    }
                }
                entranceRepository.save(e);
                yield prev;
            }
            case HANDOVER_POINT -> {
                var h = handoverPointRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("HANDOVER_POINT_NOT_FOUND", "Handover point was not found"));
                var prev = h.getVerificationStatus();
                h.setVerificationStatus(next);
                if (next == VerificationStatus.VERIFIED) {
                    h.setLastVerifiedAt(now);
                    if (hasCoordinates) {
                        h.setLocation(geometryConverter.toPoint(new CoordinateDto(request.proposedLatitude(), request.proposedLongitude(), null)));
                    }
                    if (notes != null) {
                        h.setNavigationInstructions(notes);
                    }
                }
                handoverPointRepository.save(h);
                yield prev;
            }
            case LANDMARK -> {
                var l = landmarkRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("LANDMARK_NOT_FOUND", "Landmark was not found"));
                var prev = l.getVerificationStatus();
                l.setVerificationStatus(next);
                if (next == VerificationStatus.VERIFIED && hasCoordinates) {
                    l.setLocation(geometryConverter.toPoint(new CoordinateDto(request.proposedLatitude(), request.proposedLongitude(), null)));
                }
                landmarkRepository.save(l);
                yield prev;
            }
            case ACCESS_PATH -> {
                var p = accessPathRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("ACCESS_PATH_NOT_FOUND", "Access path was not found"));
                var prev = p.getVerificationStatus();
                p.setVerificationStatus(next);
                if (next == VerificationStatus.VERIFIED && notes != null) {
                    var meta = p.getAccessibilityMetadata() == null
                            ? new java.util.LinkedHashMap<String, Object>()
                            : new java.util.LinkedHashMap<>(p.getAccessibilityMetadata());
                    meta.put("notes", notes);
                    p.setAccessibilityMetadata(meta);
                }
                accessPathRepository.save(p);
                yield prev;
            }
        };
    }
}
