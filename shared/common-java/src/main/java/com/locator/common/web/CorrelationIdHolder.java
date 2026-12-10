package com.locator.common.web;

import org.slf4j.MDC;

import java.util.Optional;
import java.util.UUID;

/**
 * Thread-local MDC accessor for the active correlation identifier.
 */
public final class CorrelationIdHolder {

    private CorrelationIdHolder() {
    }

    public static void set(String correlationId) {
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(CorrelationIdConstants.MDC_KEY, correlationId);
        }
    }

    public static Optional<String> get() {
        return Optional.ofNullable(MDC.get(CorrelationIdConstants.MDC_KEY));
    }

    public static String getOrGenerate() {
        return get().filter(id -> !id.isBlank()).orElseGet(() -> UUID.randomUUID().toString());
    }

    public static void clear() {
        MDC.remove(CorrelationIdConstants.MDC_KEY);
    }
}
