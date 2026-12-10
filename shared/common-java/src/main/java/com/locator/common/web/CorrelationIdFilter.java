package com.locator.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Extracts or generates an X-Correlation-Id header, binds it to SLF4J MDC,
 * and echoes it on the HTTP response.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String correlationId = resolveCorrelationId(request.getHeader(CorrelationIdConstants.HEADER_NAME));
        CorrelationIdHolder.set(correlationId);
        response.setHeader(CorrelationIdConstants.HEADER_NAME, correlationId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            CorrelationIdHolder.clear();
        }
    }

    private String resolveCorrelationId(String incomingHeader) {
        if (incomingHeader == null || incomingHeader.isBlank()) {
            return UUID.randomUUID().toString();
        }
        String trimmed = incomingHeader.trim();
        if (trimmed.length() > 128) {
            return UUID.randomUUID().toString();
        }
        return trimmed;
    }
}
