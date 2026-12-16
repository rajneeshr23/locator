package com.locator.handover.dto.response;

import com.locator.handover.domain.model.HandoverPointType;
import com.locator.handover.domain.model.VerificationStatus;
import com.locator.handover.dto.CoordinateDto;

import java.util.List;
import java.util.UUID;

public record RankedHandoverCandidateDto(
        UUID handoverPointId,
        String name,
        HandoverPointType pointType,
        CoordinateDto coordinate,
        int rank,
        double score,
        ScoreBreakdownDto scoreBreakdown,
        VerificationStatus verificationStatus,
        Boolean accessible,
        boolean customerPreferred,
        Double distanceMeters,
        List<String> restrictions,
        String navigationInstructions,
        String explanation
) {
}
