package com.locator.geospatial.dto.request;

import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.GeospatialEntityType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record VerificationDecisionRequest(
        @NotNull GeospatialEntityType entityType,
        @NotNull UUID entityId,
        @NotNull VerificationStatus status,
        @NotBlank @Size(max = 500) String reason
) {
}
