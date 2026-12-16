package com.locator.handover.scoring;

import com.locator.handover.domain.model.HandoverPointType;
import com.locator.handover.domain.model.VerificationStatus;
import com.locator.handover.dto.CoordinateDto;

import java.util.List;
import java.util.UUID;

public record CandidateScoringContext(
        UUID handoverPointId,
        String name,
        HandoverPointType pointType,
        CoordinateDto coordinate,
        VerificationStatus verificationStatus,
        Boolean accessible,
        boolean restricted,
        boolean closed,
        boolean unsafe,
        boolean customerPreferred,
        Double distanceMeters,
        List<String> restrictions,
        String navigationInstructions,
        Double visualClarityConfidence,
        String visualDescription,
        int successfulHandovers,
        int incorrectReports
) {
}
