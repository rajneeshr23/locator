package com.locator.handover.scoring;

import org.springframework.stereotype.Component;

@Component
public class HistoricalFeedbackScoringFactor implements ScoringFactor {

    @Override
    public String key() {
        return "historicalFeedback";
    }

    @Override
    public double weight() {
        return 0.08;
    }

    @Override
    public FactorResult score(CandidateScoringContext candidate) {
        int good = candidate.successfulHandovers();
        int bad = candidate.incorrectReports();
        int total = good + bad;
        if (total == 0) {
            return new FactorResult(0.50, "No historical delivery feedback yet");
        }
        double ratio = (good + 1.0) / (total + 2.0);
        return new FactorResult(ratio, good + " successful handover(s), " + bad + " issue report(s)");
    }
}
