package com.locator.handover.scoring;

import com.locator.handover.domain.model.VerificationStatus;
import org.springframework.stereotype.Component;

@Component
public class VerificationStatusScoringFactor implements ScoringFactor {

    @Override
    public String key() {
        return "verification";
    }

    @Override
    public double weight() {
        return 0.22;
    }

    @Override
    public FactorResult score(CandidateScoringContext candidate) {
        VerificationStatus status = candidate.verificationStatus() != null
                ? candidate.verificationStatus()
                : VerificationStatus.UNVERIFIED;
        return switch (status) {
            case VERIFIED -> new FactorResult(1.0, "Verified location");
            case PENDING_REVIEW -> new FactorResult(0.60, "Pending review");
            case UNVERIFIED -> new FactorResult(0.40, "Unverified location");
            case STALE -> new FactorResult(0.25, "Stale verification");
            case REJECTED -> new FactorResult(0.0, "Rejected");
        };
    }
}
