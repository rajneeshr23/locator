package com.locator.handover.scoring;

import com.locator.handover.dto.response.ExcludedCandidateDto;
import com.locator.handover.dto.response.RankedHandoverCandidateDto;

import java.util.List;
import java.util.UUID;

/**
 * Modular recommendation scoring abstraction designed to allow pluggable ML ranking later.
 */
public interface HandoverScoringEngine {

    RankingResult rankCandidates(List<CandidateScoringContext> candidates);

    record RankingResult(
            UUID recommendedHandoverPointId,
            boolean customerPreferenceOverridden,
            String overrideReason,
            List<RankedHandoverCandidateDto> rankedCandidates,
            List<ExcludedCandidateDto> excludedCandidates
    ) {}
}
