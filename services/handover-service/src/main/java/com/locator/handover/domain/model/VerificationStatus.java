package com.locator.handover.domain.model;

public enum VerificationStatus {
    UNVERIFIED,
    PENDING_REVIEW,
    VERIFIED,
    REJECTED,
    STALE;

    public static VerificationStatus parseLenient(String raw) {
        if (raw == null || raw.isBlank()) {
            return UNVERIFIED;
        }
        try {
            return VerificationStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return UNVERIFIED;
        }
    }
}
