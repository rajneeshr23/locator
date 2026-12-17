package com.locator.location;

import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.location.cache.RedisLocationStore;
import com.locator.location.clients.DeliveryOwnershipClient;
import com.locator.location.clients.GeospatialCorridorClient;
import com.locator.location.config.LocationProperties;
import com.locator.location.domain.entity.LocationSampleEntity;
import com.locator.location.domain.model.EstimationMode;
import com.locator.location.domain.model.LocationSource;
import com.locator.location.estimation.LocationEstimationPipeline;
import com.locator.location.messaging.OutboxWriter;
import com.locator.location.repository.LocationSampleRepository;
import com.locator.location.service.LocationService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LocationCustomerOwnershipUnitTest {

    private final LocationProperties props = new LocationProperties(
            1800, 30, 300, 80.0, 350.0, 120.0, 25.0, 45, 60.0, 0.045, 15, 25.0
    );

    @Test
    void allowsOwningCustomerAndRejectsOtherCustomerOnLiveAndHistory() {
        UUID deliveryId = UUID.randomUUID();
        UUID owningCustomerId = UUID.randomUUID();
        UUID otherCustomerId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        DeliveryOwnershipClient ownershipClient = new DeliveryOwnershipClient(
                builder.build(),
                "http://delivery-service:8083",
                true
        );

        RedisLocationStore redisStore = Mockito.mock(RedisLocationStore.class);
        LocationSampleRepository sampleRepo = Mockito.mock(LocationSampleRepository.class);
        GeospatialCorridorClient corridorClient = Mockito.mock(GeospatialCorridorClient.class);
        OutboxWriter outboxWriter = Mockito.mock(OutboxWriter.class);

        LocationSampleEntity sample = new LocationSampleEntity(
                UUID.randomUUID(), deliveryId, partnerId,
                12.9716, 77.5946, 12.9716, 77.5946, 6.0,
                3.0, 90.0, 0.95, LocationSource.FUSED, EstimationMode.GPS_FILTERED,
                Instant.now().minusSeconds(5)
        );
        when(redisStore.getDeliveryLive(deliveryId)).thenReturn(Optional.empty());
        when(sampleRepo.findTop50ByDeliveryIdOrderByRecordedAtDesc(deliveryId)).thenReturn(List.of(sample));

        LocationService service = new LocationService(
                new LocationEstimationPipeline(props),
                redisStore,
                sampleRepo,
                corridorClient,
                ownershipClient,
                outboxWriter,
                props
        );

        String deliveryJson = "{\"id\":\"" + deliveryId + "\",\"customerId\":\"" + owningCustomerId
                + "\",\"deliveryPartnerId\":\"" + partnerId + "\"}";

        // 1. Owning customer succeeds on /live and /history
        server.expect(requestTo("http://delivery-service:8083/api/v1/deliveries/" + deliveryId))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(deliveryJson, MediaType.APPLICATION_JSON));
        var live = service.getLiveDeliveryLocation(
                new LocatorUserPrincipal(owningCustomerId, "owner@locator.dev", "CUSTOMER"),
                deliveryId,
                "Bearer cust-token"
        );
        assertThat(live.deliveryId()).isEqualTo(deliveryId);
        server.verify();

        server.reset();
        server.expect(requestTo("http://delivery-service:8083/api/v1/deliveries/" + deliveryId))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(deliveryJson, MediaType.APPLICATION_JSON));
        var history = service.getSampledHistory(
                new LocatorUserPrincipal(owningCustomerId, "owner@locator.dev", "CUSTOMER"),
                deliveryId,
                "Bearer cust-token"
        );
        assertThat(history).hasSize(1);
        server.verify();

        // 2. Non-owning customer gets 403 LOCATION_FORBIDDEN
        server.reset();
        server.expect(requestTo("http://delivery-service:8083/api/v1/deliveries/" + deliveryId))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(deliveryJson, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.getLiveDeliveryLocation(
                new LocatorUserPrincipal(otherCustomerId, "other@locator.dev", "CUSTOMER"),
                deliveryId,
                "Bearer other-token"
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("not permitted");
        server.verify();

        // 3. Unassigned delivery partner gets 403 LOCATION_FORBIDDEN
        UUID otherPartnerId = UUID.randomUUID();
        assertThatThrownBy(() -> service.getLiveDeliveryLocation(
                new LocatorUserPrincipal(otherPartnerId, "other-partner@locator.dev", "DELIVERY_PARTNER"),
                deliveryId,
                "Bearer p-token"
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("another delivery partner");
    }
}
