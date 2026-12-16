package com.locator.handover.scoring;

import org.springframework.stereotype.Component;

@Component
public class DistanceScoringFactor implements ScoringFactor {

    @Override
    public String key() {
        return "distance";
    }

    @Override
    public double weight() {
        return 0.22;
    }

    @Override
    public FactorResult score(CandidateScoringContext candidate) {
        Double dist = candidate.distanceMeters();
        if (dist == null || dist < 0.0) {
            return new FactorResult(0.50, "Distance unknown");
        }
        double score = Math.max(0.05, Math.min(1.0, Math.exp(-dist / 120.0)));
        return new FactorResult(score, Math.round(dist) + "m away");
    }
}
