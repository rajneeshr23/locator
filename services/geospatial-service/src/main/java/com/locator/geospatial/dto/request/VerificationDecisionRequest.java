package com.locator.geospatial.dto.request;

import com.locator.common.domain.VerificationStatus;
import com.locator.geospatial.domain.model.GeospatialEntityType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record VerificationDecisionRequest(
        @NotNull GeospatialEntityType entityType,
        @NotNull UUID entityId,
        @NotNull VerificationStatus status,
        @NotBlank @Size(max = 500) String reason,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double proposedLatitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double proposedLongitude,
        @Size(max = 1000) String proposedAccessNotes
) {
    public VerificationDecisionRequest(
            GeospatialEntityType entityType,
            UUID entityId,
            VerificationStatus status,
            String reason
    ) {
        this(entityType, entityId, status, reason, null, null, null);
    }
}
