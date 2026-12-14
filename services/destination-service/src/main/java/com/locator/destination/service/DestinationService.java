package com.locator.destination.service;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.destination.domain.entity.DestinationEntity;
import com.locator.destination.domain.event.DestinationCreatedPayload;
import com.locator.destination.domain.event.EntranceSelectedPayload;
import com.locator.destination.dto.request.DestinationUpsertRequest;
import com.locator.destination.dto.request.SelectEntranceRequest;
import com.locator.destination.dto.response.DestinationHandoverPointRef;
import com.locator.destination.dto.response.DestinationResponse;
import com.locator.destination.mapper.DestinationMapper;
import com.locator.destination.messaging.OutboxWriter;
import com.locator.destination.repository.DestinationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class DestinationService {

    private final DestinationRepository destinationRepository;
    private final DestinationMapper destinationMapper;
    private final OutboxWriter outboxWriter;
    private final String destinationCreatedTopic;
    private final String entranceSelectedTopic;

    public DestinationService(
            DestinationRepository destinationRepository,
            DestinationMapper destinationMapper,
            OutboxWriter outboxWriter,
            @Value("${locator.kafka.topics.destination-created}") String destinationCreatedTopic,
            @Value("${locator.kafka.topics.entrance-selected}") String entranceSelectedTopic
    ) {
        this.destinationRepository = destinationRepository;
        this.destinationMapper = destinationMapper;
        this.outboxWriter = outboxWriter;
        this.destinationCreatedTopic = destinationCreatedTopic;
        this.entranceSelectedTopic = entranceSelectedTopic;
    }

    @Transactional
    public DestinationResponse createDestination(LocatorUserPrincipal principal, DestinationUpsertRequest request) {
        if (!principal.isCustomer() && !principal.isAdmin()) {
            throw LocatorException.forbidden("FORBIDDEN", "Only customers or admins can create destinations");
        }

        DestinationEntity entity = new DestinationEntity(
                UUID.randomUUID(),
                principal.userId(),
                request.name().trim(),
                request.address().trim(),
                request.buildingId(),
                trimOrNull(request.buildingName()),
                trimOrNull(request.tower()),
                trimOrNull(request.floor()),
                trimOrNull(request.flatNumber()),
                trimOrNull(request.landmarkNotes()),
                request.coordinate().latitude(),
                request.coordinate().longitude(),
                request.coordinate().accuracyMeters(),
                request.preferredEntranceId(),
                request.preferredHandoverPointId()
        );

        DestinationEntity saved = destinationRepository.saveAndFlush(entity);

        outboxWriter.enqueue(
                "Destination",
                saved.getId(),
                "DestinationCreated",
                destinationCreatedTopic,
                new DestinationCreatedPayload(
                        saved.getId(),
                        saved.getCustomerId(),
                        saved.getBuildingId(),
                        saved.getPreferredEntranceId(),
                        saved.getPreferredHandoverPointId(),
                        saved.getLatitude(),
                        saved.getLongitude(),
                        saved.getCreatedAt()
                )
        );

        if (saved.getPreferredEntranceId() != null) {
            enqueueEntranceSelected(saved, principal.userId(), saved.getCreatedAt());
        }

        return destinationMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public DestinationResponse getDestination(LocatorUserPrincipal principal, UUID id) {
        DestinationEntity entity = findOrThrow(id);
        requireReadAccess(principal, entity);
        return destinationMapper.toResponse(entity);
    }

    @Transactional(readOnly = true)
    public PageResponse<DestinationResponse> listDestinations(LocatorUserPrincipal principal, int page, int size) {
        if (!principal.isCustomer() && !principal.isAdmin()) {
            throw LocatorException.forbidden("FORBIDDEN", "Only customers or admins can list destinations");
        }
        int boundedPage = Math.max(page, 0);
        int boundedSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(boundedPage, boundedSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<DestinationEntity> result = principal.isAdmin()
                ? destinationRepository.findAll(pageable)
                : destinationRepository.findByCustomerId(principal.userId(), pageable);

        return PageResponse.of(
                result.getContent().stream().map(destinationMapper::toResponse).toList(),
                boundedPage,
                boundedSize,
                result.getTotalElements()
        );
    }

    @Transactional
    public DestinationResponse updateDestination(
            LocatorUserPrincipal principal,
            UUID id,
            DestinationUpsertRequest request
    ) {
        DestinationEntity entity = findOrThrow(id);
        requireWriteAccess(principal, entity);

        UUID previousEntranceId = entity.getPreferredEntranceId();

        entity.setName(request.name().trim());
        entity.setAddress(request.address().trim());
        entity.setBuildingId(request.buildingId());
        entity.setBuildingName(trimOrNull(request.buildingName()));
        entity.setTower(trimOrNull(request.tower()));
        entity.setFloor(trimOrNull(request.floor()));
        entity.setFlatNumber(trimOrNull(request.flatNumber()));
        entity.setLandmarkNotes(trimOrNull(request.landmarkNotes()));
        entity.setLatitude(request.coordinate().latitude());
        entity.setLongitude(request.coordinate().longitude());
        entity.setLocationAccuracy(request.coordinate().accuracyMeters());
        entity.setPreferredEntranceId(request.preferredEntranceId());
        entity.setPreferredHandoverPointId(request.preferredHandoverPointId());

        DestinationEntity saved = destinationRepository.saveAndFlush(entity);

        if (saved.getPreferredEntranceId() != null
                && !Objects.equals(previousEntranceId, saved.getPreferredEntranceId())) {
            enqueueEntranceSelected(saved, principal.userId(), Instant.now());
        }

        return destinationMapper.toResponse(saved);
    }

    @Transactional
    public DestinationResponse selectEntrance(
            LocatorUserPrincipal principal,
            UUID id,
            SelectEntranceRequest request
    ) {
        DestinationEntity entity = findOrThrow(id);
        requireWriteAccess(principal, entity);

        entity.setPreferredEntranceId(request.entranceId());
        if (request.instructions() != null && !request.instructions().isBlank()) {
            entity.setLandmarkNotes(request.instructions().trim());
        }

        DestinationEntity saved = destinationRepository.saveAndFlush(entity);
        enqueueEntranceSelected(saved, principal.userId(), Instant.now());

        return destinationMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<DestinationHandoverPointRef> getHandoverPoints(LocatorUserPrincipal principal, UUID id) {
        DestinationEntity entity = findOrThrow(id);
        requireReadAccess(principal, entity);

        if (entity.getPreferredHandoverPointId() == null) {
            return List.of();
        }
        return List.of(new DestinationHandoverPointRef(
                entity.getPreferredHandoverPointId(),
                "Preferred Handover Point",
                "CUSTOMER_PREFERRED",
                new CoordinateDto(entity.getLatitude(), entity.getLongitude(), entity.getLocationAccuracy()),
                true
        ));
    }

    private void enqueueEntranceSelected(DestinationEntity entity, UUID actorUserId, Instant when) {
        outboxWriter.enqueue(
                "Destination",
                entity.getId(),
                "EntranceSelected",
                entranceSelectedTopic,
                new EntranceSelectedPayload(
                        entity.getId(),
                        entity.getPreferredEntranceId(),
                        entity.getBuildingId(),
                        actorUserId,
                        when
                )
        );
    }

    private DestinationEntity findOrThrow(UUID id) {
        return destinationRepository.findById(id)
                .orElseThrow(() -> LocatorException.notFound("DESTINATION_NOT_FOUND", "Destination was not found"));
    }

    private static void requireReadAccess(LocatorUserPrincipal principal, DestinationEntity entity) {
        if (principal.isAdmin() || principal.isDeliveryPartner()) {
            return;
        }
        if (!entity.getCustomerId().equals(principal.userId())) {
            throw LocatorException.forbidden("FORBIDDEN", "You do not have access to this destination");
        }
    }

    private static void requireWriteAccess(LocatorUserPrincipal principal, DestinationEntity entity) {
        if (principal.isAdmin()) {
            return;
        }
        if (!entity.getCustomerId().equals(principal.userId())) {
            throw LocatorException.forbidden("FORBIDDEN", "You do not own this destination");
        }
    }

    private static String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
