package com.locator.location.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.location.dto.request.LocationUpdateBatchRequest;
import com.locator.location.dto.response.LocationEstimateResponse;
import com.locator.location.service.LocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/locations")
@Tag(name = "Locations", description = "Live delivery partner location ingestion, estimation, and tracking")
public class LocationController {

    private final LocationService locationService;

    public LocationController(LocationService locationService) {
        this.locationService = locationService;
    }

    @PostMapping("/updates")
    @PreAuthorize("hasAnyRole('DELIVERY_PARTNER','ADMIN')")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Submit single or batched partner location observations for estimation and Redis live update")
    public LocationEstimateResponse submitUpdates(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @Valid @RequestBody LocationUpdateBatchRequest request
    ) {
        return locationService.ingestBatch(principal, request);
    }

    @GetMapping("/partners/{partnerId}/latest")
    @Operation(summary = "Get the latest estimated and raw location for a delivery partner")
    public LocationEstimateResponse getPartnerLatest(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID partnerId
    ) {
        return locationService.getLatestPartnerLocation(principal, partnerId);
    }

    @GetMapping("/deliveries/{deliveryId}/live")
    @Operation(summary = "Get the latest live estimated location and confidence for an active delivery")
    public LocationEstimateResponse getDeliveryLive(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID deliveryId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken
    ) {
        return locationService.getLiveDeliveryLocation(principal, deliveryId, bearerToken);
    }

    @GetMapping("/deliveries/{deliveryId}/history")
    @Operation(summary = "Get sampled location history persisted in PostgreSQL for a delivery")
    public List<LocationEstimateResponse> getDeliveryHistory(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID deliveryId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken
    ) {
        return locationService.getSampledHistory(principal, deliveryId, bearerToken);
    }
}
