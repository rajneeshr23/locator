package com.locator.feedback.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SubmitFeedbackReportRequest(
        UUID targetLocationId,
        String targetEntityType,
        UUID deliveryId,
        UUID destinationId,
        UUID buildingId,
        UUID entranceId,
        UUID handoverPointId,
        String reportCategory,
        String reportType,
        @NotBlank @Size(max = 2000) String description,
        boolean needsMoreInfoDraft,
        @Valid LocationCorrectionProposalDto correctionProposal
) {
}
