package com.locator.common.domain;

/**
 * Verification lifecycle states shared across destinations, buildings, entrances, and handover points.
 */
public enum VerificationStatus {
    UNVERIFIED,
    PENDING_REVIEW,
    VERIFIED,
    REJECTED,
    STALE
}
