package com.locator.destination.dto.response;

import com.locator.common.domain.CoordinateDto;

import java.util.UUID;

public record DestinationHandoverPointRef(
        UUID handoverPointId,
        String name,
        String pointType,
        CoordinateDto coordinate,
        boolean preferred
) {
}
