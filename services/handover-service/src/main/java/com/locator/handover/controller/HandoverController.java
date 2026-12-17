package com.locator.handover.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.handover.dto.request.HandoverRecommendationRequest;
import com.locator.handover.dto.request.SelectHandoverPointRequest;
import com.locator.handover.dto.response.HandoverRecommendationResponse;
import com.locator.handover.dto.response.SelectHandoverPointResponse;
import com.locator.handover.service.HandoverRecommendationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/handover")
@Tag(name = "Handover", description = "Rule-based handover point recommendations, explanations, and selection confirmation")
public class HandoverController {

    private final HandoverRecommendationService recommendationService;

    public HandoverController(HandoverRecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @PostMapping("/recommendations")
    @Operation(summary = "Compute ranked handover point recommendations with score breakdowns and explanations")
    public HandoverRecommendationResponse recommend(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken,
            @Valid @RequestBody HandoverRecommendationRequest request
    ) {
        return recommendationService.recommend(principal, request, bearerToken);
    }

    @GetMapping("/recommendations/{deliveryId}")
    @Operation(summary = "Retrieve or compute ranked handover point recommendations for an active delivery")
    public HandoverRecommendationResponse getByDelivery(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID deliveryId,
            @RequestParam(required = false) Double riderLatitude,
            @RequestParam(required = false) Double riderLongitude,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken
    ) {
        return recommendationService.getRecommendationsForDelivery(principal, deliveryId, riderLatitude, riderLongitude, bearerToken);
    }

    @PostMapping("/select")
    @Operation(summary = "Confirm explicit selection of an eligible handover point for a delivery")
    public SelectHandoverPointResponse select(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String bearerToken,
            @Valid @RequestBody SelectHandoverPointRequest request
    ) {
        return recommendationService.selectHandoverPoint(principal, request, bearerToken);
    }
}
