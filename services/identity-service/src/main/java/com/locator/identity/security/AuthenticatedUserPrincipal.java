package com.locator.identity.security;

import com.locator.identity.domain.model.UserRole;

import java.util.UUID;

/**
 * Authenticated principal extracted from a verified RS256 JWT access token.
 */
public record AuthenticatedUserPrincipal(
        UUID userId,
        String email,
        UserRole role
) {
}
