package com.locator.destination.service;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.destination.domain.entity.DestinationEntity;
import com.locator.destination.dto.request.DestinationUpsertRequest;
import com.locator.destination.dto.request.SelectEntranceRequest;
import com.locator.destination.mapper.DestinationMapper;
import com.locator.destination.messaging.OutboxWriter;
import com.locator.destination.repository.DestinationRepository;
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
class DestinationServiceUnitTest {

    @Mock
    private DestinationRepository destinationRepository;
    @Mock
    private OutboxWriter outboxWriter;

    private DestinationService destinationService;

    @BeforeEach
    void setUp() {
        destinationService = new DestinationService(
                destinationRepository,
                new DestinationMapper(),
                outboxWriter,
                "locator.destination.created.v1",
                "locator.destination.entrance-selected.v1"
        );
    }

    @Test
    void createsDestinationUnverifiedAndEnqueuesOutboxEvents() {
        UUID customerId = UUID.randomUUID();
        UUID entranceId = UUID.randomUUID();
        var principal = new LocatorUserPrincipal(customerId, "asha@example.com", "CUSTOMER");

        when(destinationRepository.saveAndFlush(any(DestinationEntity.class)))
                .thenAnswer(inv -> {
                    DestinationEntity e = inv.getArgument(0);
                    return e;
                });

        var request = new DestinationUpsertRequest(
                "Home",
                "12 MG Road, Bengaluru",
                null,
                "Green Residency",
                "Tower A",
                "3",
                "A-304",
                "Blue Gate 2 signboard",
                new CoordinateDto(12.9716, 77.5946, 6.0),
                entranceId,
                null
        );

        var response = destinationService.createDestination(principal, request);

        assertThat(response.verificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
        assertThat(response.preferredEntranceId()).isEqualTo(entranceId);
        verify(outboxWriter).enqueue(eq("Destination"), any(UUID.class), eq("DestinationCreated"),
                eq("locator.destination.created.v1"), any());
        verify(outboxWriter).enqueue(eq("Destination"), any(UUID.class), eq("EntranceSelected"),
                eq("locator.destination.entrance-selected.v1"), any());
    }

    @Test
    void forbidsDeliveryPartnerFromCreatingDestinations() {
        var rider = new LocatorUserPrincipal(UUID.randomUUID(), "rider@example.com", "DELIVERY_PARTNER");
        var request = new DestinationUpsertRequest(
                "Home", "Addr", null, null, null, null, null, null,
                new CoordinateDto(12.9, 77.5, null), null, null);

        assertThatThrownBy(() -> destinationService.createDestination(rider, request))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("Only customers or admins");
    }

    @Test
    void forbidsDifferentCustomerFromUpdatingDestination() {
        UUID ownerId = UUID.randomUUID();
        UUID destId = UUID.randomUUID();
        DestinationEntity entity = new DestinationEntity(
                destId, ownerId, "Home", "Addr", null, null, null, null, null, null,
                12.97, 77.59, 5.0, null, null);
        when(destinationRepository.findById(destId)).thenReturn(Optional.of(entity));

        var otherCustomer = new LocatorUserPrincipal(UUID.randomUUID(), "other@example.com", "CUSTOMER");
        assertThatThrownBy(() -> destinationService.selectEntrance(
                otherCustomer, destId, new SelectEntranceRequest(UUID.randomUUID(), null)))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("do not own");
    }
}
