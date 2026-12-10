package com.locator.common.web;

import java.util.List;

/**
 * Standard paginated REST response wrapper.
 */
public record PageResponse<T>(
        List<T> items,
        PageMetadata pagination
) {
    public static <T> PageResponse<T> of(List<T> items, int page, int size, long totalElements) {
        return new PageResponse<>(List.copyOf(items), PageMetadata.of(page, size, totalElements));
    }
}
