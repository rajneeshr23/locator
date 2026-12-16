package com.locator.handover.scoring;

import org.springframework.stereotype.Component;

/**
 * Uses only explicitly recorded accessibility metadata; never invents or assumes accessibility when null.
 */
@Component
public class AccessibilityScoringFactor implements ScoringFactor {

    @Override
    public String key() {
        return "accessibility";
    }

    @Override
    public double weight() {
        return 0.15;
    }

    @Override
    public FactorResult score(CandidateScoringContext candidate) {
        if (Boolean.TRUE.equals(candidate.accessible())) {
            return new FactorResult(1.0, "Accessible");
        }
        if (Boolean.FALSE.equals(candidate.accessible())) {
            return new FactorResult(0.0, "Marked inaccessible");
        }
        return new FactorResult(0.50, "Accessibility metadata unavailable");
    }
}
