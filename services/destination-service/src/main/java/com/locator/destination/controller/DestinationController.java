package com.locator.destination.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.destination.dto.request.DestinationUpsertRequest;
import com.locator.destination.dto.request.SelectEntranceRequest;
import com.locator.destination.dto.response.DestinationHandoverPointRef;
import com.locator.destination.dto.response.DestinationResponse;
import com.locator.destination.service.DestinationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/destinations")
@Tag(name = "Destinations", description = "Customer destination management and preferred entrance/handover references")
@SecurityRequirement(name = "bearerAuth")
public class DestinationController {

    private final DestinationService destinationService;

    public DestinationController(DestinationService destinationService) {
        this.destinationService = destinationService;
    }

    @PostMapping
    @Operation(summary = "Create a delivery destination")
    public ResponseEntity<DestinationResponse> createDestination(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @Valid @RequestBody DestinationUpsertRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(destinationService.createDestination(principal, request));
    }

    @GetMapping
    @Operation(summary = "List customer destinations")
    public ResponseEntity<PageResponse<DestinationResponse>> listDestinations(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(destinationService.listDestinations(principal, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get destination by ID")
    public ResponseEntity<DestinationResponse> getDestination(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(destinationService.getDestination(principal, id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update destination details and preferences")
    public ResponseEntity<DestinationResponse> updateDestination(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody DestinationUpsertRequest request
    ) {
        return ResponseEntity.ok(destinationService.updateDestination(principal, id, request));
    }

    @PostMapping("/{id}/entrances")
    @Operation(summary = "Select preferred entrance for destination")
    public ResponseEntity<DestinationResponse> selectEntrance(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody SelectEntranceRequest request
    ) {
        return ResponseEntity.ok(destinationService.selectEntrance(principal, id, request));
    }

    @GetMapping("/{id}/handover-points")
    @Operation(summary = "Retrieve handover points associated with destination")
    public ResponseEntity<List<DestinationHandoverPointRef>> getHandoverPoints(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(destinationService.getHandoverPoints(principal, id));
    }
}
