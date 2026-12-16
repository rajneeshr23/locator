package com.locator.handover.dto.response;

public record ScoreBreakdownDto(
        double distanceScore,
        double accessibilityScore,
        double verificationScore,
        double customerPreferenceScore,
        double visualClarityScore,
        double historicalFeedbackScore
) {
}
