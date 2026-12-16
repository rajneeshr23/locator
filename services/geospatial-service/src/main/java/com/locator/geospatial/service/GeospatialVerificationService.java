package com.locator.geospatial.service;

import com.locator.common.domain.VerificationStatus;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.geospatial.domain.entity.LocationVerificationEntity;
import com.locator.geospatial.domain.model.GeospatialEntityType;
import com.locator.geospatial.dto.request.VerificationDecisionRequest;
import com.locator.geospatial.dto.response.LocationVerificationResponse;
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
    private final GeospatialMapper mapper;

    public GeospatialVerificationService(
            BuildingRepository buildingRepository,
            EntranceRepository entranceRepository,
            HandoverPointRepository handoverPointRepository,
            LandmarkRepository landmarkRepository,
            AccessPathRepository accessPathRepository,
            LocationVerificationRepository verificationRepository,
            GeospatialMapper mapper
    ) {
        this.buildingRepository = buildingRepository;
        this.entranceRepository = entranceRepository;
        this.handoverPointRepository = handoverPointRepository;
        this.landmarkRepository = landmarkRepository;
        this.accessPathRepository = accessPathRepository;
        this.verificationRepository = verificationRepository;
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
        VerificationStatus previous = applyStatus(request.entityType(), request.entityId(), request.status(), now);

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

    private VerificationStatus applyStatus(
            GeospatialEntityType type,
            UUID id,
            VerificationStatus next,
            Instant now
    ) {
        return switch (type) {
            case BUILDING -> {
                var b = buildingRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("BUILDING_NOT_FOUND", "Building was not found"));
                var prev = b.getVerificationStatus();
                b.setVerificationStatus(next);
                buildingRepository.save(b);
                yield prev;
            }
            case ENTRANCE -> {
                var e = entranceRepository.findById(id)
                        .orElseThrow(() -> LocatorException.notFound("ENTRANCE_NOT_FOUND", "Entrance was not found"));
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
}
