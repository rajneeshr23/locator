package com.locator.common.error;

/**
 * Field-level validation error detail included in ErrorResponse payloads.
 */
public record FieldErrorDetail(
        String field,
        String message,
        Object rejectedValue
) {
}
