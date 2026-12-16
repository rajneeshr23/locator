package com.locator.geospatial.dto.response;

public record GeofenceCheckResponse(
        boolean insideBoundary,
        boolean withinRadius,
        double distanceMeters
) {
}
