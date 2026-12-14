package com.locator.identity.dto.request;

import com.locator.identity.domain.model.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(min = 2, max = 120) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @Size(max = 20) @Pattern(regexp = "^$|^[+0-9\\-\\s]{7,20}$", message = "Invalid phone format") String phone,
        @NotBlank @Size(min = 8, max = 128) String password,
        @NotNull UserRole role,
        @Size(min = 2, max = 10) String preferredLanguage
) {
}
