package com.locator.navigation.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.navigation.dto.request.RecalculateRouteRequest;
import com.locator.navigation.dto.request.RouteRequest;
import com.locator.navigation.dto.response.RouteResponse;
import com.locator.navigation.service.NavigationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/navigation")
@Tag(name = "Navigation", description = "Provider-independent routing, entrance/handover targeting, and route recalculation")
public class NavigationController {

    private final NavigationService navigationService;

    public NavigationController(NavigationService navigationService) {
        this.navigationService = navigationService;
    }

    @PostMapping("/routes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Calculate a route with alternatives and last-50m entrance/handover guidance")
    public RouteResponse generateRoute(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken,
            @Valid @RequestBody RouteRequest request
    ) {
        return navigationService.generateRoute(principal, request, bearerToken);
    }

    @GetMapping("/routes/{routeId}")
    @Operation(summary = "Retrieve route metadata, geometry, and last-50m guidance")
    public RouteResponse getRoute(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID routeId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken
    ) {
        return navigationService.getRouteById(principal, routeId, bearerToken);
    }

    @PostMapping("/routes/{routeId}/recalculate")
    @Operation(summary = "Recalculate route from updated origin or handover point")
    public RouteResponse recalculateRoute(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID routeId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken,
            @Valid @RequestBody RecalculateRouteRequest request
    ) {
        return navigationService.recalculateRoute(principal, routeId, request, bearerToken);
    }

    @GetMapping("/deliveries/{deliveryId}/active-route")
    @Operation(summary = "Retrieve the currently active route for a delivery")
    public RouteResponse getActiveDeliveryRoute(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID deliveryId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken
    ) {
        return navigationService.getActiveDeliveryRoute(principal, deliveryId, bearerToken);
    }
}
