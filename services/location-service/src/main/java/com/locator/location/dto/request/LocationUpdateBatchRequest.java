package com.locator.location.dto.request;

import com.locator.location.dto.CorridorSegmentDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record LocationUpdateBatchRequest(
        @NotNull(message = "deliveryId is required")
        UUID deliveryId,
        UUID partnerId,
        @NotEmpty(message = "observations must contain at least 1 entry")
        @Size(max = 50, message = "observations batch size cannot exceed 50")
        @Valid
        List<LocationObservationInput> observations,
        @Valid
        List<CorridorSegmentDto> corridorSegments
) {
}
