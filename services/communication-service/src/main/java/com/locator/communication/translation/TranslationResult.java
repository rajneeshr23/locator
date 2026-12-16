package com.locator.communication.translation;

import java.util.List;

public record TranslationResult(
        String translatedText,
        String detectedSourceLanguage,
        String targetLanguage,
        String status,
        String provider,
        List<String> preservedEntities
) {
    public static TranslationResult sameLanguage(String sourceLanguage, String targetLanguage) {
        return new TranslationResult(
                null,
                sourceLanguage,
                targetLanguage,
                "SAME_LANGUAGE",
                "none",
                List.of()
        );
    }

    public static TranslationResult fallbackOriginalOnly(String sourceLanguage, String targetLanguage, String reason) {
        return new TranslationResult(
                null,
                sourceLanguage,
                targetLanguage,
                "FALLBACK_ORIGINAL_ONLY",
                reason,
                List.of()
        );
    }
}
