package com.locator.handover.dto.request;

import com.locator.handover.dto.CandidatePointInput;
import com.locator.handover.dto.CoordinateDto;
import jakarta.validation.Valid;

import java.util.List;
import java.util.UUID;

public record HandoverRecommendationRequest(
        UUID deliveryId,
        UUID destinationId,
        UUID buildingId,
        @Valid CoordinateDto riderCoordinate,
        @Valid CoordinateDto destinationCoordinate,
        UUID customerPreferredPointId,
        @Valid List<CandidatePointInput> candidatePoints
) {
}
