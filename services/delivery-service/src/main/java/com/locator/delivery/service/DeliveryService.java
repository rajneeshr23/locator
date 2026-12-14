package com.locator.delivery.service;

import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.delivery.client.DestinationClient;
import com.locator.delivery.domain.entity.DeliveryEntity;
import com.locator.delivery.domain.event.DeliveryAssignedPayload;
import com.locator.delivery.domain.event.HandoverCompletedPayload;
import com.locator.delivery.domain.event.HandoverPointSelectedPayload;
import com.locator.delivery.domain.model.DeliveryStatus;
import com.locator.delivery.dto.request.AssignDeliveryPartnerRequest;
import com.locator.delivery.dto.request.CompleteDeliveryRequest;
import com.locator.delivery.dto.request.CreateDeliveryRequest;
import com.locator.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.locator.delivery.dto.response.DeliveryResponse;
import com.locator.delivery.dto.response.DestinationSummary;
import com.locator.delivery.mapper.DeliveryMapper;
import com.locator.delivery.messaging.OutboxWriter;
import com.locator.delivery.repository.DeliveryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Service
public class DeliveryService {

    private final DeliveryRepository deliveryRepository;
    private final DeliveryMapper deliveryMapper;
    private final DestinationClient destinationClient;
    private final OutboxWriter outboxWriter;
    private final String deliveryAssignedTopic;
    private final String handoverSelectedTopic;
    private final String handoverCompletedTopic;

    public DeliveryService(
            DeliveryRepository deliveryRepository,
            DeliveryMapper deliveryMapper,
            DestinationClient destinationClient,
            OutboxWriter outboxWriter,
            @Value("${locator.kafka.topics.delivery-assigned}") String deliveryAssignedTopic,
            @Value("${locator.kafka.topics.handover-selected}") String handoverSelectedTopic,
            @Value("${locator.kafka.topics.handover-completed}") String handoverCompletedTopic
    ) {
        this.deliveryRepository = deliveryRepository;
        this.deliveryMapper = deliveryMapper;
        this.destinationClient = destinationClient;
        this.outboxWriter = outboxWriter;
        this.deliveryAssignedTopic = deliveryAssignedTopic;
        this.handoverSelectedTopic = handoverSelectedTopic;
        this.handoverCompletedTopic = handoverCompletedTopic;
    }

    @Transactional
    public DeliveryResponse createDelivery(
            LocatorUserPrincipal principal,
            String bearerToken,
            CreateDeliveryRequest request
    ) {
        if (principal.isDeliveryPartner()) {
            throw LocatorException.forbidden("FORBIDDEN", "Delivery partners cannot create deliveries");
        }
        if (principal.isCustomer() && !principal.userId().equals(request.customerId())) {
            throw LocatorException.forbidden("FORBIDDEN", "Customers can only create deliveries for themselves");
        }

        DestinationSummary destination = destinationClient.getDestination(request.destinationId(), bearerToken);
        if (destination == null) {
            throw LocatorException.notFound("DESTINATION_NOT_FOUND", "Referenced destination was not found");
        }
        if (!destination.customerId().equals(request.customerId())) {
            throw LocatorException.badRequest("DESTINATION_OWNER_MISMATCH",
                    "Destination does not belong to the specified customer");
        }

        UUID effectiveHandoverPointId = request.selectedHandoverPointId() != null
                ? request.selectedHandoverPointId()
                : destination.preferredHandoverPointId();

        DeliveryStatus initialStatus = request.deliveryPartnerId() != null
                ? DeliveryStatus.ASSIGNED
                : DeliveryStatus.CREATED;

        DeliveryEntity entity = new DeliveryEntity(
                UUID.randomUUID(),
                request.customerId(),
                request.deliveryPartnerId(),
                request.destinationId(),
                effectiveHandoverPointId,
                initialStatus
        );

        DeliveryEntity saved = deliveryRepository.saveAndFlush(entity);

        if (saved.getDeliveryPartnerId() != null) {
            enqueueDeliveryAssigned(saved, saved.getCreatedAt());
        }
        if (saved.getSelectedHandoverPointId() != null) {
            boolean overridden = destination.preferredHandoverPointId() != null
                    && !Objects.equals(destination.preferredHandoverPointId(), saved.getSelectedHandoverPointId());
            enqueueHandoverSelected(saved, principal.userId(), overridden, saved.getCreatedAt());
        }

        return deliveryMapper.toResponse(saved);
    }

    @Transactional
    public DeliveryResponse assignPartner(
            LocatorUserPrincipal principal,
            UUID deliveryId,
            AssignDeliveryPartnerRequest request
    ) {
        if (!principal.isAdmin() && !principal.isCustomer()) {
            throw LocatorException.forbidden("FORBIDDEN", "Only admins or owning customers can assign partners");
        }
        DeliveryEntity entity = findOrThrow(deliveryId);
        if (principal.isCustomer() && !entity.getCustomerId().equals(principal.userId())) {
            throw LocatorException.forbidden("FORBIDDEN", "You do not own this delivery");
        }
        if (!entity.getStatus().canTransitionTo(DeliveryStatus.ASSIGNED)) {
            throw LocatorException.badRequest("INVALID_STATUS_TRANSITION",
                    "Cannot assign partner in status " + entity.getStatus());
        }

        entity.setDeliveryPartnerId(request.deliveryPartnerId());
        entity.setStatus(DeliveryStatus.ASSIGNED);
        if (request.selectedHandoverPointId() != null) {
            entity.setSelectedHandoverPointId(request.selectedHandoverPointId());
        }

        DeliveryEntity saved = deliveryRepository.saveAndFlush(entity);
        Instant now = Instant.now();
        enqueueDeliveryAssigned(saved, now);
        if (request.selectedHandoverPointId() != null) {
            enqueueHandoverSelected(saved, principal.userId(), false, now);
        }
        return deliveryMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<DeliveryResponse> listDeliveries(LocatorUserPrincipal principal, int page, int size) {
        int boundedPage = Math.max(page, 0);
        int boundedSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(boundedPage, boundedSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<DeliveryEntity> result;
        if (principal.isAdmin()) {
            result = deliveryRepository.findAll(pageable);
        } else if (principal.isDeliveryPartner()) {
            result = deliveryRepository.findByDeliveryPartnerId(principal.userId(), pageable);
        } else {
            result = deliveryRepository.findByCustomerId(principal.userId(), pageable);
        }

        return PageResponse.of(
                result.getContent().stream().map(deliveryMapper::toResponse).toList(),
                boundedPage,
                boundedSize,
                result.getTotalElements()
        );
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(LocatorUserPrincipal principal, UUID id) {
        DeliveryEntity entity = findOrThrow(id);
        requireParticipantOrAdmin(principal, entity);
        return deliveryMapper.toResponse(entity);
    }

    @Transactional
    public DeliveryResponse updateStatus(
            LocatorUserPrincipal principal,
            UUID id,
            UpdateDeliveryStatusRequest request
    ) {
        DeliveryEntity entity = findOrThrow(id);
        requirePartnerOrAdminForProgress(principal, entity, request.status());

        if (!entity.getStatus().canTransitionTo(request.status())) {
            throw LocatorException.badRequest("INVALID_STATUS_TRANSITION",
                    "Cannot transition delivery from " + entity.getStatus() + " to " + request.status());
        }

        entity.setStatus(request.status());
        if (request.notes() != null && !request.notes().isBlank()) {
            entity.setStatusNotes(request.notes().trim());
        }
        if (request.status() == DeliveryStatus.COMPLETED && entity.getCompletedAt() == null) {
            entity.setCompletedAt(Instant.now());
        }

        DeliveryEntity saved = deliveryRepository.saveAndFlush(entity);
        if (saved.getStatus() == DeliveryStatus.COMPLETED && saved.getDeliveryPartnerId() != null) {
            enqueueHandoverCompleted(saved, true);
        }
        return deliveryMapper.toResponse(saved);
    }

    @Transactional
    public DeliveryResponse completeDelivery(
            LocatorUserPrincipal principal,
            UUID id,
            CompleteDeliveryRequest request
    ) {
        boolean confirmedManually = request == null || request.confirmedManually() == null || request.confirmedManually();
        if (!confirmedManually) {
            throw LocatorException.badRequest("MANUAL_CONFIRMATION_REQUIRED",
                    "Delivery completion requires explicit manual confirmation");
        }

        DeliveryEntity entity = findOrThrow(id);
        requirePartnerOrAdminForProgress(principal, entity, DeliveryStatus.COMPLETED);

        if (!entity.getStatus().canTransitionTo(DeliveryStatus.COMPLETED) || entity.getStatus() == DeliveryStatus.COMPLETED) {
            throw LocatorException.badRequest("INVALID_STATUS_TRANSITION",
                    "Delivery cannot be completed from status " + entity.getStatus());
        }

        if (entity.getDeliveryPartnerId() == null) {
            throw LocatorException.badRequest("PARTNER_NOT_ASSIGNED",
                    "Cannot complete delivery without an assigned delivery partner");
        }

        Instant now = Instant.now();
        if (request != null && request.handoverPointId() != null
                && !Objects.equals(entity.getSelectedHandoverPointId(), request.handoverPointId())) {
            entity.setSelectedHandoverPointId(request.handoverPointId());
            enqueueHandoverSelected(entity, principal.userId(), true, now);
        }

        entity.setStatus(DeliveryStatus.COMPLETED);
        entity.setCompletedAt(now);

        DeliveryEntity saved = deliveryRepository.saveAndFlush(entity);
        enqueueHandoverCompleted(saved, true);
        return deliveryMapper.toResponse(saved);
    }

    private void enqueueDeliveryAssigned(DeliveryEntity saved, Instant when) {
        outboxWriter.enqueue(
                "Delivery",
                saved.getId(),
                "DeliveryAssigned",
                deliveryAssignedTopic,
                new DeliveryAssignedPayload(
                        saved.getId(),
                        saved.getCustomerId(),
                        saved.getDeliveryPartnerId(),
                        saved.getDestinationId(),
                        saved.getSelectedHandoverPointId(),
                        when
                )
        );
    }

    private void enqueueHandoverSelected(
            DeliveryEntity saved,
            UUID actorId,
            boolean overridden,
            Instant when
    ) {
        outboxWriter.enqueue(
                "Delivery",
                saved.getId(),
                "HandoverPointSelected",
                handoverSelectedTopic,
                new HandoverPointSelectedPayload(
                        saved.getId(),
                        saved.getDestinationId(),
                        saved.getSelectedHandoverPointId(),
                        actorId,
                        overridden,
                        when
                )
        );
    }

    private void enqueueHandoverCompleted(DeliveryEntity saved, boolean confirmedManually) {
        outboxWriter.enqueue(
                "Delivery",
                saved.getId(),
                "HandoverCompleted",
                handoverCompletedTopic,
                new HandoverCompletedPayload(
                        saved.getId(),
                        saved.getDestinationId(),
                        saved.getDeliveryPartnerId(),
                        saved.getSelectedHandoverPointId(),
                        confirmedManually,
                        saved.getCompletedAt()
                )
        );
    }

    private DeliveryEntity findOrThrow(UUID id) {
        return deliveryRepository.findById(id)
                .orElseThrow(() -> LocatorException.notFound("DELIVERY_NOT_FOUND", "Delivery was not found"));
    }

    private static void requireParticipantOrAdmin(LocatorUserPrincipal principal, DeliveryEntity entity) {
        if (principal.isAdmin()) {
            return;
        }
        boolean isOwner = entity.getCustomerId().equals(principal.userId());
        boolean isAssignedPartner = entity.getDeliveryPartnerId() != null
                && entity.getDeliveryPartnerId().equals(principal.userId());
        if (!isOwner && !isAssignedPartner) {
            throw LocatorException.forbidden("FORBIDDEN", "You do not have access to this delivery");
        }
    }

    private static void requirePartnerOrAdminForProgress(
            LocatorUserPrincipal principal,
            DeliveryEntity entity,
            DeliveryStatus targetStatus
    ) {
        if (principal.isAdmin()) {
            return;
        }
        if (targetStatus == DeliveryStatus.CANCELLED && entity.getCustomerId().equals(principal.userId())) {
            return;
        }
        boolean isAssignedPartner = principal.isDeliveryPartner()
                && entity.getDeliveryPartnerId() != null
                && entity.getDeliveryPartnerId().equals(principal.userId());
        if (!isAssignedPartner) {
            throw LocatorException.forbidden("FORBIDDEN", "Only the assigned delivery partner or admin can update this delivery");
        }
    }
}
