package com.locator.navigation.provider;

import com.locator.navigation.domain.model.TravelProfile;
import com.locator.navigation.dto.CoordinateDto;
import com.locator.navigation.dto.ManeuverStepDto;
import com.locator.navigation.dto.RouteAlternativeDto;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Deterministic offline routing adapter used when NAVIGATION_PROVIDER=mock.
 */
@Component
public class MockNavigationProvider implements NavigationProvider {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    @Override
    public String providerId() {
        return "mock";
    }

    @Override
    public ProviderRouteResult calculateRoute(ProviderRouteRequest request) {
        double straightMeters = haversineMeters(
                request.origin().latitude(),
                request.origin().longitude(),
                request.destination().latitude(),
                request.destination().longitude()
        );
        double routeDistance = Math.max(25.0, Math.round(straightMeters * 1.18 * 10.0) / 10.0);
        double speedMps = speedForProfile(request.profile());
        long durationSeconds = Math.max(15L, Math.round(routeDistance / speedMps));

        CoordinateDto midPoint = new CoordinateDto(
                (request.origin().latitude() + request.destination().latitude()) / 2.0,
                (request.origin().longitude() + request.destination().longitude()) / 2.0,
                5.0
        );
        String polyline = PolylineEncoder.encode(List.of(request.origin(), midPoint, request.destination()));

        long firstLegSec = Math.max(5L, Math.round(durationSeconds * 0.45));
        long secondLegSec = Math.max(5L, durationSeconds - firstLegSec - 5L);
        List<ManeuverStepDto> steps = List.of(
                new ManeuverStepDto(
                        "Head toward primary approach road",
                        Math.round(routeDistance * 0.45 * 10.0) / 10.0,
                        firstLegSec,
                        "depart",
                        "straight",
                        "Approach Corridor",
                        request.origin()
                ),
                new ManeuverStepDto(
                        "Continue toward destination entrance gatehouse",
                        Math.round(routeDistance * 0.50 * 10.0) / 10.0,
                        secondLegSec,
                        "turn",
                        "right",
                        "Gate Access Lane",
                        midPoint
                ),
                new ManeuverStepDto(
                        "Arrive at selected entrance / handover drop point",
                        Math.round(routeDistance * 0.05 * 10.0) / 10.0,
                        5L,
                        "arrive",
                        "straight",
                        "Handover Zone",
                        request.destination()
                )
        );

        List<RouteAlternativeDto> alternatives = request.includeAlternatives()
                ? List.of(buildAlternative(request, routeDistance, durationSeconds, midPoint))
                : List.of();

        return new ProviderRouteResult(
                providerId(),
                routeDistance,
                durationSeconds,
                polyline,
                steps,
                alternatives
        );
    }

    private RouteAlternativeDto buildAlternative(
            ProviderRouteRequest request,
            double primaryDistance,
            long primaryDuration,
            CoordinateDto midPoint
    ) {
        CoordinateDto altWaypoint = new CoordinateDto(
                midPoint.latitude() + 0.0012,
                midPoint.longitude() - 0.0010,
                5.0
        );
        double altDistance = Math.round(primaryDistance * 1.14 * 10.0) / 10.0;
        long altDuration = Math.round(primaryDuration * 1.12);
        String altPolyline = PolylineEncoder.encode(List.of(request.origin(), altWaypoint, request.destination()));
        List<ManeuverStepDto> altSteps = List.of(
                new ManeuverStepDto(
                        "Take alternate outer service road",
                        Math.round(altDistance * 0.6 * 10.0) / 10.0,
                        Math.round(altDuration * 0.6),
                        "turn",
                        "left",
                        "Outer Service Lane",
                        request.origin()
                ),
                new ManeuverStepDto(
                        "Rejoin destination access lane and arrive",
                        Math.round(altDistance * 0.4 * 10.0) / 10.0,
                        Math.max(5L, altDuration - Math.round(altDuration * 0.6)),
                        "arrive",
                        "straight",
                        "Gate Access Lane",
                        request.destination()
                )
        );
        return new RouteAlternativeDto(
                1,
                "Alternate via Outer Service Lane",
                altDistance,
                altDuration,
                altPolyline,
                altSteps
        );
    }

    private double speedForProfile(TravelProfile profile) {
        return switch (profile != null ? profile : TravelProfile.TWO_WHEELER) {
            case DRIVING -> 11.0;
            case TWO_WHEELER -> 9.0;
            case WALKING -> 1.4;
        };
    }

    private double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        return EARTH_RADIUS_METERS * 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
    }
}
