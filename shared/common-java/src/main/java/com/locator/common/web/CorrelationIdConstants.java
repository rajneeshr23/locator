package com.locator.common.web;

/**
 * Standard HTTP header and logging MDC key constants for request correlation.
 */
public final class CorrelationIdConstants {

    public static final String HEADER_NAME = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    private CorrelationIdConstants() {
    }
}
