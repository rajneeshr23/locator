package com.locator.handover;

import com.locator.common.error.LocatorException;
import com.locator.handover.domain.model.HandoverPointType;
import com.locator.handover.domain.model.VerificationStatus;
import com.locator.handover.dto.CoordinateDto;
import com.locator.handover.scoring.AccessibilityScoringFactor;
import com.locator.handover.scoring.CandidateScoringContext;
import com.locator.handover.scoring.CustomerPreferenceScoringFactor;
import com.locator.handover.scoring.DistanceScoringFactor;
import com.locator.handover.scoring.HandoverScoringEngine;
import com.locator.handover.scoring.HistoricalFeedbackScoringFactor;
import com.locator.handover.scoring.RuleBasedHandoverScoringEngine;
import com.locator.handover.scoring.VerificationStatusScoringFactor;
import com.locator.handover.scoring.VisualClarityScoringFactor;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleBasedHandoverScoringEngineUnitTest {

    private final RuleBasedHandoverScoringEngine engine = new RuleBasedHandoverScoringEngine(List.of(
            new DistanceScoringFactor(),
            new AccessibilityScoringFactor(),
            new VerificationStatusScoringFactor(),
            new CustomerPreferenceScoringFactor(),
            new VisualClarityScoringFactor(),
            new HistoricalFeedbackScoringFactor()
    ));

    @Test
    void ranksVerifiedAccessibleCloserPointAheadOfUnverifiedDistantPointAndDoesNotFabricateMissingMetadata() {
        UUID verifiedId = UUID.randomUUID();
        UUID unknownId = UUID.randomUUID();

        CandidateScoringContext verified = new CandidateScoringContext(
                verifiedId, "Main Security Cabin", HandoverPointType.SECURITY_CABIN,
                new CoordinateDto(12.9716, 77.5946, null),
                VerificationStatus.VERIFIED, true, false, false, false, false,
                15.0, List.of(), "Leave with guard", 0.90, "Blue gatehouse", 5, 0
        );
        CandidateScoringContext unknownMeta = new CandidateScoringContext(
                unknownId, "Rear Tower Lobby", HandoverPointType.TOWER_ENTRANCE,
                new CoordinateDto(12.9730, 77.5960, null),
                VerificationStatus.UNVERIFIED, null, false, false, false, false,
                220.0, List.of(), null, null, null, 0, 0
        );

        HandoverScoringEngine.RankingResult result = engine.rankCandidates(List.of(unknownMeta, verified));

        assertThat(result.recommendedHandoverPointId()).isEqualTo(verifiedId);
        assertThat(result.rankedCandidates()).hasSize(2);
        assertThat(result.rankedCandidates().get(0).rank()).isEqualTo(1);
        assertThat(result.rankedCandidates().get(1).accessible()).isNull();
        assertThat(result.rankedCandidates().get(1).scoreBreakdown().accessibilityScore()).isEqualTo(0.5);
        assertThat(result.rankedCandidates().get(1).explanation()).contains("Accessibility metadata unavailable");
        assertThat(result.rankedCandidates().get(1).explanation()).contains("No visual analysis cues on record");
    }

    @Test
    void customerPreferenceTakesTopPriorityWhenEligibleAndSafe() {
        UUID preferredId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();

        CandidateScoringContext preferred = new CandidateScoringContext(
                preferredId, "Customer Balcony Drop", HandoverPointType.CUSTOMER_SELECTED_MEETING_POINT,
                new CoordinateDto(12.9718, 77.5948, null),
                VerificationStatus.PENDING_REVIEW, true, false, false, false, true,
                40.0, List.of(), "Meet at Tower A portico", null, null, 0, 0
        );
        CandidateScoringContext other = new CandidateScoringContext(
                otherId, "Main Gate", HandoverPointType.MAIN_GATE,
                new CoordinateDto(12.9716, 77.5946, null),
                VerificationStatus.VERIFIED, true, false, false, false, false,
                10.0, List.of(), null, 0.9, null, 4, 0
        );

        HandoverScoringEngine.RankingResult result = engine.rankCandidates(List.of(other, preferred));

        assertThat(result.recommendedHandoverPointId()).isEqualTo(preferredId);
        assertThat(result.customerPreferenceOverridden()).isFalse();
        assertThat(result.overrideReason()).isNull();
    }

    @Test
    void excludesRestrictedAndInaccessibleCandidatesAndOverridesUnsafeCustomerPreferenceWithExplanation() {
        UUID unsafePreferredId = UUID.randomUUID();
        UUID restrictedId = UUID.randomUUID();
        UUID safeFallbackId = UUID.randomUUID();

        CandidateScoringContext unsafePreferred = new CandidateScoringContext(
                unsafePreferredId, "West Service Gate", HandoverPointType.DESIGNATED_PICKUP_ZONE,
                new CoordinateDto(12.9717, 77.5947, null),
                VerificationStatus.VERIFIED, true, true, false, true, true,
                10.0, List.of("Gate closed after 20:00"), null, null, null, 0, 2
        );
        CandidateScoringContext inaccessible = new CandidateScoringContext(
                restrictedId, "Steep Stairs Entrance", HandoverPointType.PEDESTRIAN_ENTRANCE,
                new CoordinateDto(12.9719, 77.5949, null),
                VerificationStatus.VERIFIED, false, false, false, false, false,
                20.0, List.of(), null, null, null, 0, 0
        );
        CandidateScoringContext safeFallback = new CandidateScoringContext(
                safeFallbackId, "North Main Gate", HandoverPointType.MAIN_GATE,
                new CoordinateDto(12.9716, 77.5946, null),
                VerificationStatus.VERIFIED, true, false, false, false, false,
                35.0, List.of(), "Drop at reception desk", null, null, 3, 0
        );

        HandoverScoringEngine.RankingResult result = engine.rankCandidates(
                List.of(unsafePreferred, inaccessible, safeFallback)
        );

        assertThat(result.recommendedHandoverPointId()).isEqualTo(safeFallbackId);
        assertThat(result.customerPreferenceOverridden()).isTrue();
        assertThat(result.overrideReason()).contains("West Service Gate");
        assertThat(result.rankedCandidates()).extracting("handoverPointId")
                .containsExactly(safeFallbackId);
        assertThat(result.excludedCandidates()).hasSize(2);
    }

    @Test
    void throwsWhenAllCandidatesAreRestrictedOrRejected() {
        CandidateScoringContext rejected = new CandidateScoringContext(
                UUID.randomUUID(), "Old Gate", HandoverPointType.MAIN_GATE,
                null, VerificationStatus.REJECTED, true, false, false, false, false,
                10.0, List.of(), null, null, null, 0, 1
        );

        assertThatThrownBy(() -> engine.rankCandidates(List.of(rejected)))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("restricted");
    }
}
