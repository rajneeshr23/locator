package com.locator.common.security;

import java.util.UUID;

/**
 * Authenticated user identity extracted from a verified RS256 JWT access token.
 */
public record LocatorUserPrincipal(
        UUID userId,
        String email,
        String role
) {
    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    public boolean isCustomer() {
        return "CUSTOMER".equals(role);
    }

    public boolean isDeliveryPartner() {
        return "DELIVERY_PARTNER".equals(role);
    }
}
