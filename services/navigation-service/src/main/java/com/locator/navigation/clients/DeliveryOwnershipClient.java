package com.locator.navigation.clients;

import com.fasterxml.jackson.databind.JsonNode;
import com.locator.common.error.LocatorException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component
public class DeliveryOwnershipClient {

    private static final Logger log = LoggerFactory.getLogger(DeliveryOwnershipClient.class);

    private final RestClient restClient;
    private final String deliveryServiceUrl;
    private final boolean enforceCustomerOwnership;

    @Autowired
    public DeliveryOwnershipClient(
            @Value("${locator.navigation.delivery-service-url:}") String deliveryServiceUrl,
            @Value("${locator.navigation.enforce-customer-delivery-ownership:false}") boolean enforceCustomerOwnership
    ) {
        this(buildDefaultClient(), deliveryServiceUrl, enforceCustomerOwnership);
    }

    public DeliveryOwnershipClient(
            RestClient restClient,
            String deliveryServiceUrl,
            boolean enforceCustomerOwnership
    ) {
        this.restClient = restClient;
        this.deliveryServiceUrl = deliveryServiceUrl == null ? "" : deliveryServiceUrl.trim().replaceAll("/+$", "");
        this.enforceCustomerOwnership = enforceCustomerOwnership;
    }

    public void assertCustomerOwnsDelivery(UUID deliveryId, UUID callerCustomerId, String bearerToken) {
        if (!enforceCustomerOwnership) {
            return;
        }
        if (deliveryServiceUrl.isBlank()) {
            throw new LocatorException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "DELIVERY_SERVICE_UNCONFIGURED",
                    "delivery-service URL must be configured when customer ownership verification is enabled"
            );
        }
        try {
            String url = deliveryServiceUrl + "/api/v1/deliveries/" + deliveryId;
            RestClient.RequestHeadersSpec<?> req = restClient.get().uri(url);
            if (bearerToken != null && !bearerToken.isBlank()) {
                req = req.header(HttpHeaders.AUTHORIZATION, bearerToken);
            }
            JsonNode body = req.retrieve().body(JsonNode.class);
            String ownerRaw = body == null ? "" : body.path("customerId").asText("").trim();
            if (ownerRaw.isEmpty() || !callerCustomerId.toString().equals(ownerRaw)) {
                throw LocatorException.forbidden(
                        "NAVIGATION_FORBIDDEN",
                        "Customer is not permitted to view navigation route for delivery " + deliveryId
                );
            }
        } catch (LocatorException ex) {
            throw ex;
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.NotFound ex) {
            throw LocatorException.forbidden(
                    "NAVIGATION_FORBIDDEN",
                    "Customer is not permitted to view navigation route for delivery " + deliveryId
            );
        } catch (Exception ex) {
            log.warn("Failed verifying customer ownership for delivery={}: {}", deliveryId, ex.getMessage());
            throw new LocatorException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "DELIVERY_OWNERSHIP_CHECK_FAILED",
                    "Unable to verify delivery ownership with delivery-service"
            );
        }
    }

    private static RestClient buildDefaultClient() {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory rf = new JdkClientHttpRequestFactory(httpClient);
        rf.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder().requestFactory(rf).build();
    }
}
