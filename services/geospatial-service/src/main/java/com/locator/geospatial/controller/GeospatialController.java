package com.locator.geospatial.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.geospatial.dto.request.BuildingUpsertRequest;
import com.locator.geospatial.dto.request.CreateAccessPathRequest;
import com.locator.geospatial.dto.request.CreateLandmarkRequest;
import com.locator.geospatial.dto.request.EntranceUpsertRequest;
import com.locator.geospatial.dto.request.GeofenceCheckRequest;
import com.locator.geospatial.dto.request.HandoverPointUpsertRequest;
import com.locator.geospatial.dto.response.AccessPathResponse;
import com.locator.geospatial.dto.response.BuildingDetailsResponse;
import com.locator.geospatial.dto.response.BuildingResponse;
import com.locator.geospatial.dto.response.EntranceResponse;
import com.locator.geospatial.dto.response.GeofenceCheckResponse;
import com.locator.geospatial.dto.response.HandoverPointResponse;
import com.locator.geospatial.dto.response.LandmarkResponse;
import com.locator.geospatial.service.BuildingService;
import com.locator.geospatial.service.EntranceAndHandoverService;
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
@RequestMapping("/api/v1/geospatial")
@Tag(name = "Geospatial", description = "PostGIS buildings, entrances, handover points, landmarks, access paths, and geofencing")
@SecurityRequirement(name = "bearerAuth")
public class GeospatialController {

    private final BuildingService buildingService;
    private final EntranceAndHandoverService entranceAndHandoverService;

    public GeospatialController(
            BuildingService buildingService,
            EntranceAndHandoverService entranceAndHandoverService
    ) {
        this.buildingService = buildingService;
        this.entranceAndHandoverService = entranceAndHandoverService;
    }

    @PostMapping("/buildings")
    @Operation(summary = "Register a building (initial verificationStatus is UNVERIFIED)")
    public ResponseEntity<BuildingResponse> createBuilding(@Valid @RequestBody BuildingUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(buildingService.createBuilding(request));
    }

    @PutMapping("/buildings/{id}")
    @Operation(summary = "Update a building location or metadata")
    public ResponseEntity<BuildingResponse> updateBuilding(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody BuildingUpsertRequest request
    ) {
        return ResponseEntity.ok(buildingService.updateBuilding(principal, id, request));
    }

    @GetMapping("/buildings")
    @Operation(summary = "List or search buildings")
    public ResponseEntity<PageResponse<BuildingResponse>> listBuildings(
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(buildingService.listBuildings(query, page, size));
    }

    @GetMapping("/buildings/{id}")
    @Operation(summary = "Get building by ID")
    public ResponseEntity<BuildingResponse> getBuilding(@PathVariable UUID id) {
        return ResponseEntity.ok(buildingService.getBuilding(id));
    }

    @GetMapping("/buildings/{id}/details")
    @Operation(summary = "Get building with all entrances, handover points, landmarks, and access paths")
    public ResponseEntity<BuildingDetailsResponse> getBuildingDetails(@PathVariable UUID id) {
        return ResponseEntity.ok(buildingService.getBuildingDetails(id));
    }

    @PostMapping("/entrances")
    @Operation(summary = "Add an entrance for a building")
    public ResponseEntity<EntranceResponse> createEntrance(@Valid @RequestBody EntranceUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(entranceAndHandoverService.createEntrance(request));
    }

    @PutMapping("/entrances/{id}")
    @Operation(summary = "Update an entrance")
    public ResponseEntity<EntranceResponse> updateEntrance(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody EntranceUpsertRequest request
    ) {
        return ResponseEntity.ok(entranceAndHandoverService.updateEntrance(principal, id, request));
    }

    @GetMapping("/buildings/{buildingId}/entrances")
    @Operation(summary = "List entrances for a building")
    public ResponseEntity<List<EntranceResponse>> listBuildingEntrances(@PathVariable UUID buildingId) {
        return ResponseEntity.ok(entranceAndHandoverService.getBuildingEntrances(buildingId));
    }

    @GetMapping("/entrances/nearby")
    @Operation(summary = "Find nearby entrances using PostGIS ST_DWithin")
    public ResponseEntity<List<EntranceResponse>> findNearbyEntrances(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam(defaultValue = "250") int radiusMeters,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return ResponseEntity.ok(entranceAndHandoverService.findNearbyEntrances(latitude, longitude, radiusMeters, limit));
    }

    @PostMapping("/handover-points")
    @Operation(summary = "Create a handover point for a building")
    public ResponseEntity<HandoverPointResponse> createHandoverPoint(
            @Valid @RequestBody HandoverPointUpsertRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(entranceAndHandoverService.createHandoverPoint(request));
    }

    @PutMapping("/handover-points/{id}")
    @Operation(summary = "Update a handover point")
    public ResponseEntity<HandoverPointResponse> updateHandoverPoint(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody HandoverPointUpsertRequest request
    ) {
        return ResponseEntity.ok(entranceAndHandoverService.updateHandoverPoint(principal, id, request));
    }

    @GetMapping("/buildings/{buildingId}/handover-points")
    @Operation(summary = "List handover points for a building")
    public ResponseEntity<List<HandoverPointResponse>> listBuildingHandoverPoints(@PathVariable UUID buildingId) {
        return ResponseEntity.ok(entranceAndHandoverService.getBuildingHandoverPoints(buildingId));
    }

    @GetMapping("/handover-points/nearby")
    @Operation(summary = "Find nearby handover points using PostGIS ST_DWithin")
    public ResponseEntity<List<HandoverPointResponse>> findNearbyHandoverPoints(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam(defaultValue = "250") int radiusMeters,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return ResponseEntity.ok(
                entranceAndHandoverService.findNearbyHandoverPoints(latitude, longitude, radiusMeters, limit));
    }

    @PostMapping("/landmarks")
    @Operation(summary = "Create a landmark for a building")
    public ResponseEntity<LandmarkResponse> createLandmark(@Valid @RequestBody CreateLandmarkRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(buildingService.createLandmark(request));
    }

    @GetMapping("/buildings/{buildingId}/landmarks")
    @Operation(summary = "List landmarks for a building")
    public ResponseEntity<List<LandmarkResponse>> listBuildingLandmarks(@PathVariable UUID buildingId) {
        return ResponseEntity.ok(buildingService.getBuildingLandmarks(buildingId));
    }

    @PostMapping("/access-paths")
    @Operation(summary = "Create an internal access path for a building")
    public ResponseEntity<AccessPathResponse> createAccessPath(@Valid @RequestBody CreateAccessPathRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(buildingService.createAccessPath(request));
    }

    @GetMapping("/buildings/{buildingId}/access-paths")
    @Operation(summary = "List access paths for a building")
    public ResponseEntity<List<AccessPathResponse>> listBuildingAccessPaths(@PathVariable UUID buildingId) {
        return ResponseEntity.ok(buildingService.getBuildingAccessPaths(buildingId));
    }

    @PostMapping("/geofence/check")
    @Operation(summary = "Check whether a coordinate falls inside or within radius of a building geofence")
    public ResponseEntity<GeofenceCheckResponse> checkGeofence(@Valid @RequestBody GeofenceCheckRequest request) {
        return ResponseEntity.ok(buildingService.checkGeofence(request));
    }
}
