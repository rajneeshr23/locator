package com.locator.communication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SendMessageRequest(
        @NotBlank @Size(max = 2000) String originalText,
        String sourceLanguage,
        String targetLanguage,
        List<String> preserveEntities,
        String templateKey,
        String clientMessageId
) {
}
