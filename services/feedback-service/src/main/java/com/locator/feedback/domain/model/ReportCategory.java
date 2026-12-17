package com.locator.feedback.domain.model;

import com.locator.common.error.LocatorException;

import java.util.Locale;

public enum ReportCategory {
    INCORRECT_ENTRANCE,
    WRONG_HANDOVER_POINT,
    INACCESSIBLE_PATH,
    INCORRECT_PHOTOGRAPH,
    OUTDATED_INFORMATION,
    INCORRECT_LOCATION_COORDINATES,
    NAVIGATION_FAILURE;

    public static ReportCategory parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw LocatorException.badRequest("INVALID_REPORT_CATEGORY", "Report category is required");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("INCORRECT_COORDINATES".equals(normalized)) {
            return INCORRECT_LOCATION_COORDINATES;
        }
        try {
            return ReportCategory.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw LocatorException.badRequest("INVALID_REPORT_CATEGORY", "Unsupported report category: " + raw);
        }
    }
}
