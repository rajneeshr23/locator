package com.locator.handover.scoring;

public interface ScoringFactor {

    String key();

    double weight();

    FactorResult score(CandidateScoringContext candidate);

    record FactorResult(double score, String explanation) {}
}
