package com.locator.handover.scoring;

import com.locator.common.error.LocatorException;
import com.locator.handover.domain.model.VerificationStatus;
import com.locator.handover.dto.response.ExcludedCandidateDto;
import com.locator.handover.dto.response.RankedHandoverCandidateDto;
import com.locator.handover.dto.response.ScoreBreakdownDto;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Component
public class RuleBasedHandoverScoringEngine implements HandoverScoringEngine {

    private static final List<String> DISQUALIFYING_RESTRICTION_TERMS = List.of(
            "closed", "blocked", "restricted", "prohibited", "unsafe", "no_access", "no access"
    );

    private final List<ScoringFactor> factors;

    public RuleBasedHandoverScoringEngine(List<ScoringFactor> factors) {
        this.factors = factors;
    }

    @Override
    public RankingResult rankCandidates(List<CandidateScoringContext> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            throw LocatorException.notFound("HANDOVER_NO_CANDIDATES", "No candidate handover points available");
        }

        List<ScoredEntry> eligible = new ArrayList<>();
        List<ExcludedCandidateDto> excluded = new ArrayList<>();
        String overrideReason = null;
        boolean customerPreferenceOverridden = false;

        for (CandidateScoringContext candidate : candidates) {
            String disqualificationReason = checkDisqualification(candidate);
            if (disqualificationReason != null) {
                excluded.add(new ExcludedCandidateDto(
                        candidate.handoverPointId(),
                        candidate.name(),
                        candidate.pointType(),
                        candidate.verificationStatus(),
                        candidate.customerPreferred(),
                        candidate.restrictions() != null ? candidate.restrictions() : List.of(),
                        disqualificationReason
                ));
                if (candidate.customerPreferred()) {
                    customerPreferenceOverridden = true;
                    overrideReason = "Customer-preferred handover point '" + candidate.name()
                            + "' was excluded: " + disqualificationReason;
                }
                continue;
            }
            eligible.add(scoreCandidate(candidate));
        }

        if (eligible.isEmpty()) {
            throw LocatorException.badRequest(
                    "HANDOVER_ALL_CANDIDATES_EXCLUDED",
                    "All candidate handover points are currently restricted, unsafe, rejected, or inaccessible"
            );
        }

        eligible.sort(
                Comparator.comparing(ScoredEntry::customerPreferred).reversed()
                        .thenComparing(Comparator.comparingDouble(ScoredEntry::totalScore).reversed())
                        .thenComparing(e -> e.context().name(), String.CASE_INSENSITIVE_ORDER)
        );

        List<RankedHandoverCandidateDto> ranked = new ArrayList<>(eligible.size());
        for (int i = 0; i < eligible.size(); i++) {
            ScoredEntry entry = eligible.get(i);
            CandidateScoringContext ctx = entry.context();
            ranked.add(new RankedHandoverCandidateDto(
                    ctx.handoverPointId(),
                    ctx.name(),
                    ctx.pointType(),
                    ctx.coordinate(),
                    i + 1,
                    entry.totalScore(),
                    entry.breakdown(),
                    ctx.verificationStatus(),
                    ctx.accessible(),
                    ctx.customerPreferred(),
                    ctx.distanceMeters(),
                    ctx.restrictions() != null ? ctx.restrictions() : List.of(),
                    ctx.navigationInstructions(),
                    entry.explanation()
            ));
        }

        UUID topId = ranked.getFirst().handoverPointId();
        return new RankingResult(topId, customerPreferenceOverridden, overrideReason, ranked, excluded);
    }

    private ScoredEntry scoreCandidate(CandidateScoringContext ctx) {
        Map<String, ScoringFactor.FactorResult> results = new LinkedHashMap<>();
        double weightedSum = 0.0;
        double totalWeight = 0.0;
        List<String> reasons = new ArrayList<>();

        for (ScoringFactor factor : factors) {
            ScoringFactor.FactorResult res = factor.score(ctx);
            results.put(factor.key(), res);
            weightedSum += res.score() * factor.weight();
            totalWeight += factor.weight();
            reasons.add(res.explanation());
        }

        double normalized = totalWeight > 0.0 ? round3(weightedSum / totalWeight) : 0.0;
        ScoreBreakdownDto breakdown = new ScoreBreakdownDto(
                round3(scoreOf(results, "distance", 0.5)),
                round3(scoreOf(results, "accessibility", 0.5)),
                round3(scoreOf(results, "verification", 0.4)),
                round3(scoreOf(results, "customerPreference", 0.3)),
                round3(scoreOf(results, "visualClarity", 0.5)),
                round3(scoreOf(results, "historicalFeedback", 0.5))
        );

        String explanation = String.join("; ", reasons) + ".";
        return new ScoredEntry(ctx, normalized, breakdown, explanation);
    }

    private String checkDisqualification(CandidateScoringContext candidate) {
        if (candidate.unsafe()) {
            return "Marked unsafe for parcel handover";
        }
        if (candidate.closed()) {
            return "Entrance or handover point is currently closed";
        }
        if (candidate.restricted()) {
            return "Access is restricted";
        }
        if (Boolean.FALSE.equals(candidate.accessible())) {
            return "Marked inaccessible";
        }
        if (candidate.verificationStatus() == VerificationStatus.REJECTED) {
            return "Verification status is REJECTED";
        }
        if (candidate.restrictions() != null) {
            for (String item : candidate.restrictions()) {
                if (item == null) {
                    continue;
                }
                String lower = item.toLowerCase(Locale.ROOT);
                for (String term : DISQUALIFYING_RESTRICTION_TERMS) {
                    if (lower.contains(term)) {
                        return "Restriction applied: " + item;
                    }
                }
            }
        }
        return null;
    }

    private double scoreOf(Map<String, ScoringFactor.FactorResult> map, String key, double fallback) {
        ScoringFactor.FactorResult r = map.get(key);
        return r != null ? r.score() : fallback;
    }

    private double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private record ScoredEntry(
            CandidateScoringContext context,
            double totalScore,
            ScoreBreakdownDto breakdown,
            String explanation
    ) {
        boolean customerPreferred() {
            return context.customerPreferred();
        }
    }
}
