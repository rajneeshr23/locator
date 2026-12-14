package com.locator.destination.dto.request;

import com.locator.common.domain.CoordinateDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record DestinationUpsertRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 500) String address,
        UUID buildingId,
        @Size(max = 160) String buildingName,
        @Size(max = 60) String tower,
        @Size(max = 30) String floor,
        @Size(max = 40) String flatNumber,
        @Size(max = 500) String landmarkNotes,
        @NotNull @Valid CoordinateDto coordinate,
        UUID preferredEntranceId,
        UUID preferredHandoverPointId
) {
}
