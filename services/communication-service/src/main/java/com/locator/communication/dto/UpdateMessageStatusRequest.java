package com.locator.communication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateMessageStatusRequest(
        @NotBlank
        @Pattern(regexp = "DELIVERED|READ", message = "status must be DELIVERED or READ")
        String status
) {
}
