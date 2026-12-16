package com.locator.handover.dto;

import com.locator.handover.domain.model.HandoverPointType;
import com.locator.handover.domain.model.VerificationStatus;
import jakarta.validation.Valid;

import java.util.List;
import java.util.UUID;

public record CandidatePointInput(
        UUID handoverPointId,
        String name,
        HandoverPointType pointType,
        @Valid CoordinateDto coordinate,
        VerificationStatus verificationStatus,
        Boolean accessible,
        boolean restricted,
        boolean closed,
        boolean unsafe,
        List<String> restrictions,
        String navigationInstructions
) {
}
