package com.locator.common.error;

import java.time.Instant;
import java.util.List;

/**
 * Standardized REST error payload returned across all Locator services.
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String errorCode,
        String message,
        String correlationId,
        String path,
        List<FieldErrorDetail> fieldErrors
) {
    public ErrorResponse {
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public static ErrorResponse of(
            int status,
            String errorCode,
            String message,
            String correlationId,
            String path,
            List<FieldErrorDetail> fieldErrors
    ) {
        return new ErrorResponse(
                Instant.now(),
                status,
                errorCode,
                message,
                correlationId,
                path,
                fieldErrors
        );
    }
}
