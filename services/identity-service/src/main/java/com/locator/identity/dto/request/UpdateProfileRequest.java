package com.locator.identity.dto.request;

import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(min = 2, max = 120) String name,
        @Size(min = 2, max = 10) String preferredLanguage
) {
}
