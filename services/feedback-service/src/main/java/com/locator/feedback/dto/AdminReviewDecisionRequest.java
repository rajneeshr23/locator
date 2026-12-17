package com.locator.feedback.dto;

import com.locator.feedback.domain.model.FeedbackReviewStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record AdminReviewDecisionRequest(
        @NotNull FeedbackReviewStatus decision,
        @NotBlank @Size(max = 500) String reviewReason,
        boolean applyCorrectionProposal,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double overrideLatitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double overrideLongitude,
        UUID overrideEntranceId,
        UUID overrideHandoverPointId,
        @Size(max = 500) String overrideAccessNotes
) {
}
