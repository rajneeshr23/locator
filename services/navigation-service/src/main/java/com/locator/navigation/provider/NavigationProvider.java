package com.locator.navigation.provider;

import com.locator.navigation.domain.model.TravelProfile;
import com.locator.navigation.dto.CoordinateDto;
import com.locator.navigation.dto.ManeuverStepDto;
import com.locator.navigation.dto.RouteAlternativeDto;

import java.util.List;

/**
 * Provider-independent routing abstraction isolating third-party SDK/API DTOs from Locator domain services.
 */
public interface NavigationProvider {

    String providerId();

    ProviderRouteResult calculateRoute(ProviderRouteRequest request);

    record ProviderRouteRequest(
            CoordinateDto origin,
            CoordinateDto destination,
            TravelProfile profile,
            boolean includeAlternatives
    ) {}

    record ProviderRouteResult(
            String provider,
            double distanceMeters,
            long durationSeconds,
            String encodedPolyline,
            List<ManeuverStepDto> steps,
            List<RouteAlternativeDto> alternatives
    ) {}
}
