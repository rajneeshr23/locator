package com.locator.identity.dto.request;

import com.locator.identity.domain.model.UserRole;
import jakarta.validation.constraints.NotNull;

public record UpdateRoleRequest(
        @NotNull UserRole role
) {
}
