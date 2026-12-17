package com.locator.feedback.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record LocationCorrectionProposalDto(
        @DecimalMin("-90.0") @DecimalMax("90.0") Double currentLatitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double currentLongitude,
        UUID currentEntranceId,
        UUID currentHandoverPointId,
        @Size(max = 500) String currentAccessNotes,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double proposedLatitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double proposedLongitude,
        UUID proposedEntranceId,
        UUID proposedHandoverPointId,
        @Size(max = 500) String proposedAccessNotes,
        UUID supportingMediaId
) {
}
