package com.locator.destination.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SelectEntranceRequest(
        @NotNull UUID entranceId,
        @Size(max = 500) String instructions
) {
}
