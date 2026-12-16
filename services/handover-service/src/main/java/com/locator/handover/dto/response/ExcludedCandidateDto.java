package com.locator.handover.dto.response;

import com.locator.handover.domain.model.HandoverPointType;
import com.locator.handover.domain.model.VerificationStatus;

import java.util.List;
import java.util.UUID;

public record ExcludedCandidateDto(
        UUID handoverPointId,
        String name,
        HandoverPointType pointType,
        VerificationStatus verificationStatus,
        boolean customerPreferred,
        List<String> restrictions,
        String exclusionReason
) {
}
