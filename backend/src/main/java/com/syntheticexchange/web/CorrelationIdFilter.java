package com.syntheticexchange.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Establishes one safe correlation identifier for the complete request. The
 * value is returned to the caller and made available to API error responses.
 */
public final class CorrelationIdFilter extends OncePerRequestFilter {
    public static final String HEADER_NAME = "X-Correlation-ID";
    public static final String REQUEST_ATTRIBUTE = CorrelationIdFilter.class.getName() + ".correlationId";

    private static final String MDC_KEY = "correlationId";
    private static final int MAX_LENGTH = 128;
    private static final Pattern SAFE_VALUE = Pattern.compile("[A-Za-z0-9._:-]+");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String correlationId = normalizeOrGenerate(request.getHeader(HEADER_NAME));
        String previousMdcValue = MDC.get(MDC_KEY);

        request.setAttribute(REQUEST_ATTRIBUTE, correlationId);
        response.setHeader(HEADER_NAME, correlationId);
        MDC.put(MDC_KEY, correlationId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            if (previousMdcValue == null) {
                MDC.remove(MDC_KEY);
            } else {
                MDC.put(MDC_KEY, previousMdcValue);
            }
        }
    }

    public static String get(HttpServletRequest request) {
        Object requestValue = request.getAttribute(REQUEST_ATTRIBUTE);
        if (requestValue instanceof String value && !value.isBlank()) {
            return value;
        }

        String mdcValue = MDC.get(MDC_KEY);
        if (mdcValue != null && !mdcValue.isBlank()) {
            return mdcValue;
        }

        String generated = UUID.randomUUID().toString();
        request.setAttribute(REQUEST_ATTRIBUTE, generated);
        return generated;
    }

    private static String normalizeOrGenerate(String supplied) {
        if (supplied != null) {
            String candidate = supplied.strip();
            if (!candidate.isEmpty()
                    && candidate.length() <= MAX_LENGTH
                    && SAFE_VALUE.matcher(candidate).matches()) {
                return candidate;
            }
        }
        return UUID.randomUUID().toString();
    }
}
