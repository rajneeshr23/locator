package com.locator.delivery.client;

import com.locator.common.error.LocatorException;
import com.locator.common.web.CorrelationIdConstants;
import com.locator.common.web.CorrelationIdHolder;
import com.locator.delivery.dto.response.DestinationSummary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

@Component
public class RestDestinationClient implements DestinationClient {

    private final RestClient restClient;

    public RestDestinationClient(
            RestClient.Builder builder,
            @Value("${locator.clients.destination-service-url}") String baseUrl
    ) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    @Override
    public DestinationSummary getDestination(UUID destinationId, String bearerToken) {
        try {
            return restClient.get()
                    .uri("/api/v1/destinations/{id}", destinationId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .header(CorrelationIdConstants.HEADER_NAME, CorrelationIdHolder.getOrGenerate())
                    .retrieve()
                    .body(DestinationSummary.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw LocatorException.notFound("DESTINATION_NOT_FOUND", "Referenced destination was not found");
        } catch (HttpClientErrorException.Forbidden ex) {
            throw LocatorException.forbidden("DESTINATION_ACCESS_DENIED", "Caller cannot access referenced destination");
        } catch (RestClientException ex) {
            throw LocatorException.badGateway("DESTINATION_SERVICE_UNAVAILABLE",
                    "Failed to retrieve destination from destination-service", ex);
        }
    }
}
