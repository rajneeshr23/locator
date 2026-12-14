package com.locator.delivery.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.delivery.dto.request.AssignDeliveryPartnerRequest;
import com.locator.delivery.dto.request.CompleteDeliveryRequest;
import com.locator.delivery.dto.request.CreateDeliveryRequest;
import com.locator.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.locator.delivery.dto.response.DeliveryResponse;
import com.locator.delivery.service.DeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/deliveries")
@Tag(name = "Deliveries", description = "Simulated delivery assignment, status progression, and completion workflows")
@SecurityRequirement(name = "bearerAuth")
public class DeliveryController {

    private final DeliveryService deliveryService;

    public DeliveryController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @PostMapping
    @Operation(summary = "Create a simulated delivery assignment")
    public ResponseEntity<DeliveryResponse> createDelivery(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            Authentication authentication,
            @Valid @RequestBody CreateDeliveryRequest request
    ) {
        String bearerToken = authentication.getCredentials() instanceof Jwt jwt ? jwt.getTokenValue() : "";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(deliveryService.createDelivery(principal, bearerToken, request));
    }

    @PostMapping("/{id}/assign")
    @Operation(summary = "Assign a delivery partner to an existing delivery")
    public ResponseEntity<DeliveryResponse> assignPartner(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody AssignDeliveryPartnerRequest request
    ) {
        return ResponseEntity.ok(deliveryService.assignPartner(principal, id, request));
    }

    @GetMapping
    @Operation(summary = "List deliveries for authenticated customer, assigned rider, or admin")
    public ResponseEntity<PageResponse<DeliveryResponse>> listDeliveries(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(deliveryService.listDeliveries(principal, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve delivery details")
    public ResponseEntity<DeliveryResponse> getDelivery(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(deliveryService.getDelivery(principal, id));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update delivery status")
    public ResponseEntity<DeliveryResponse> updateStatus(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDeliveryStatusRequest request
    ) {
        return ResponseEntity.ok(deliveryService.updateStatus(principal, id, request));
    }

    @PostMapping("/{id}/complete")
    @Operation(summary = "Manually confirm handover and complete delivery")
    public ResponseEntity<DeliveryResponse> completeDelivery(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id,
            @RequestBody(required = false) CompleteDeliveryRequest request
    ) {
        return ResponseEntity.ok(deliveryService.completeDelivery(principal, id, request));
    }
}
