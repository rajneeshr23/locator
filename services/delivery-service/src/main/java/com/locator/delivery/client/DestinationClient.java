package com.locator.delivery.client;

import com.locator.delivery.dto.response.DestinationSummary;

import java.util.UUID;

public interface DestinationClient {

    DestinationSummary getDestination(UUID destinationId, String bearerToken);
}
