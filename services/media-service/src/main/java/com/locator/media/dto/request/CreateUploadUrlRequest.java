package com.locator.media.dto.request;

import com.locator.media.domain.model.MediaCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateUploadUrlRequest(
        MediaCategory category,
        UUID destinationId,
        UUID entranceId,
        UUID handoverPointId,
        @NotBlank(message = "contentType is required")
        @Pattern(regexp = "image/(jpeg|png|webp)", message = "contentType must be image/jpeg, image/png, or image/webp")
        String contentType,
        @Min(value = 1, message = "fileSizeBytes must be positive")
        @Max(value = 10_485_760, message = "fileSizeBytes cannot exceed 10485760")
        long fileSizeBytes,
        @Size(max = 500, message = "description must be 500 characters or fewer")
        String description
) {
}
