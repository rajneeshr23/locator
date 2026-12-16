package com.locator.communication.translation;

import java.util.List;

public interface TranslationClient {
    TranslationResult translate(
            String originalText,
            String sourceLanguage,
            String targetLanguage,
            List<String> preserveEntities,
            String correlationId,
            String rawBearerToken
    );
}
