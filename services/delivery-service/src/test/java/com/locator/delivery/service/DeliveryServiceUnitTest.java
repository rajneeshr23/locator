package com.locator.delivery.service;

import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.delivery.client.DestinationClient;
import com.locator.delivery.domain.entity.DeliveryEntity;
import com.locator.delivery.domain.model.DeliveryStatus;
import com.locator.delivery.dto.request.CompleteDeliveryRequest;
import com.locator.delivery.dto.request.CreateDeliveryRequest;
import com.locator.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.locator.delivery.dto.response.DestinationSummary;
import com.locator.delivery.mapper.DeliveryMapper;
import com.locator.delivery.messaging.OutboxWriter;
import com.locator.delivery.repository.DeliveryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryServiceUnitTest {

    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private DestinationClient destinationClient;
    @Mock
    private OutboxWriter outboxWriter;

    private DeliveryService deliveryService;

    @BeforeEach
    void setUp() {
        deliveryService = new DeliveryService(
                deliveryRepository,
                new DeliveryMapper(),
                destinationClient,
                outboxWriter,
                "locator.delivery.assigned.v1",
                "locator.handover.selected.v1",
                "locator.delivery.handover-completed.v1"
        );
    }

    @Test
    void inheritsDestinationPreferredHandoverAndEnqueuesAssignedAndSelectedEvents() {
        UUID customerId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        UUID destId = UUID.randomUUID();
        UUID prefHandoverId = UUID.randomUUID();

        var principal = new LocatorUserPrincipal(customerId, "cust@example.com", "CUSTOMER");
        when(destinationClient.getDestination(destId, "jwt"))
                .thenReturn(new DestinationSummary(destId, customerId, null, prefHandoverId));
        when(deliveryRepository.saveAndFlush(any(DeliveryEntity.class)))
                .thenAnswer(inv -> {
                    DeliveryEntity e = inv.getArgument(0);
                    return e;
                });

        var response = deliveryService.createDelivery(
                principal, "jwt", new CreateDeliveryRequest(customerId, partnerId, destId, null));

        assertThat(response.status()).isEqualTo(DeliveryStatus.ASSIGNED);
        assertThat(response.selectedHandoverPointId()).isEqualTo(prefHandoverId);
        verify(outboxWriter).enqueue(eq("Delivery"), any(UUID.class), eq("DeliveryAssigned"),
                eq("locator.delivery.assigned.v1"), any());
        verify(outboxWriter).enqueue(eq("Delivery"), any(UUID.class), eq("HandoverPointSelected"),
                eq("locator.handover.selected.v1"), any());
    }

    @Test
    void requiresManualConfirmationToCompleteDelivery() {
        UUID partnerId = UUID.randomUUID();
        UUID deliveryId = UUID.randomUUID();
        var partner = new LocatorUserPrincipal(partnerId, "rider@example.com", "DELIVERY_PARTNER");

        assertThatThrownBy(() -> deliveryService.completeDelivery(
                partner, deliveryId, new CompleteDeliveryRequest(null, false)))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("manual confirmation");
    }

    @Test
    void rejectsInvalidStatusTransitionFromCompleted() {
        UUID partnerId = UUID.randomUUID();
        UUID deliveryId = UUID.randomUUID();
        DeliveryEntity entity = new DeliveryEntity(
                deliveryId, UUID.randomUUID(), partnerId, UUID.randomUUID(), null, DeliveryStatus.COMPLETED);
        when(deliveryRepository.findById(deliveryId)).thenReturn(Optional.of(entity));

        var partner = new LocatorUserPrincipal(partnerId, "rider@example.com", "DELIVERY_PARTNER");
        assertThatThrownBy(() -> deliveryService.updateStatus(
                partner, deliveryId, new UpdateDeliveryStatusRequest(DeliveryStatus.EN_ROUTE, null)))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("Cannot transition");
    }
}
