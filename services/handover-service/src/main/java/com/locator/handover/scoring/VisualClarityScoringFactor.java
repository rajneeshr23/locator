package com.locator.handover.scoring;

import org.springframework.stereotype.Component;

@Component
public class VisualClarityScoringFactor implements ScoringFactor {

    @Override
    public String key() {
        return "visualClarity";
    }

    @Override
    public double weight() {
        return 0.07;
    }

    @Override
    public FactorResult score(CandidateScoringContext candidate) {
        Double clarity = candidate.visualClarityConfidence();
        if (clarity == null) {
            return new FactorResult(0.50, "No visual analysis cues on record");
        }
        double clamped = Math.max(0.0, Math.min(1.0, clarity));
        String note = candidate.visualDescription() != null && !candidate.visualDescription().isBlank()
                ? "Visual cues verified"
                : "Visual confidence " + Math.round(clamped * 100) + "%";
        return new FactorResult(clamped, note);
    }
}
