package com.locator.handover.scoring;

import org.springframework.stereotype.Component;

@Component
public class CustomerPreferenceScoringFactor implements ScoringFactor {

    @Override
    public String key() {
        return "customerPreference";
    }

    @Override
    public double weight() {
        return 0.26;
    }

    @Override
    public FactorResult score(CandidateScoringContext candidate) {
        if (candidate.customerPreferred()) {
            return new FactorResult(1.0, "Customer-preferred handover point");
        }
        return new FactorResult(0.30, "Alternative candidate");
    }
}
