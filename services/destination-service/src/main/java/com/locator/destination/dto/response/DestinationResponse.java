package com.locator.destination.dto.response;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.domain.VerificationStatus;

import java.time.Instant;
import java.util.UUID;

public record DestinationResponse(
        UUID id,
        UUID customerId,
        String name,
        String address,
        UUID buildingId,
        String buildingName,
        String tower,
        String floor,
        String flatNumber,
        String landmarkNotes,
        CoordinateDto coordinate,
        UUID preferredEntranceId,
        UUID preferredHandoverPointId,
        VerificationStatus verificationStatus,
        Instant createdAt,
        Instant updatedAt
) {
}
