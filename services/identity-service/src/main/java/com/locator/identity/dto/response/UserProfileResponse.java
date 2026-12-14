package com.locator.identity.dto.response;

import com.locator.identity.domain.model.UserRole;

import java.time.Instant;
import java.util.UUID;

public record UserProfileResponse(
        UUID id,
        String name,
        String email,
        String phone,
        UserRole role,
        String preferredLanguage,
        Instant createdAt,
        Instant updatedAt
) {
}
