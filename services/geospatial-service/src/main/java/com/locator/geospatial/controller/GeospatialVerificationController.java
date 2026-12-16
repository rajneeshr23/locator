package com.locator.geospatial.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.geospatial.domain.model.GeospatialEntityType;
import com.locator.geospatial.dto.request.VerificationDecisionRequest;
import com.locator.geospatial.dto.response.LocationVerificationResponse;
import com.locator.geospatial.service.GeospatialVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/geospatial/verifications")
@Tag(name = "Geospatial Verification", description = "Admin location verification transitions and audit trail")
@SecurityRequirement(name = "bearerAuth")
public class GeospatialVerificationController {

    private final GeospatialVerificationService verificationService;

    public GeospatialVerificationController(GeospatialVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @PatchMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update verification status for a geospatial entity (ADMIN role required)")
    public ResponseEntity<LocationVerificationResponse> verifyLocation(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @Valid @RequestBody VerificationDecisionRequest request
    ) {
        return ResponseEntity.ok(verificationService.verifyLocation(principal, request));
    }

    @GetMapping("/{entityType}/{entityId}")
    @Operation(summary = "Retrieve verification audit history for a geospatial entity")
    public ResponseEntity<List<LocationVerificationResponse>> getHistory(
            @PathVariable GeospatialEntityType entityType,
            @PathVariable UUID entityId
    ) {
        return ResponseEntity.ok(verificationService.getHistory(entityType, entityId));
    }
}
