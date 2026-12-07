package com.clinic.security;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Attaches a short request identifier and operation name to SLF4J MDC for every HTTP request.
 * Logs only safe operational metadata (never passwords, cookies, CSRF tokens, or request bodies).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiRequestIdFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String MDC_REQUEST_ID = "requestId";
    public static final String MDC_OPERATION = "operation";

    private static final Logger log = LoggerFactory.getLogger(ApiRequestIdFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String requestId = resolveRequestId(request.getHeader(REQUEST_ID_HEADER));
        String operation = request.getMethod() + " " + request.getRequestURI();
        long startNanos = System.nanoTime();

        MDC.put(MDC_REQUEST_ID, requestId);
        MDC.put(MDC_OPERATION, operation);
        response.setHeader(REQUEST_ID_HEADER, requestId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            if (request.getRequestURI().startsWith("/api/")) {
                long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
                log.info("op=\"{}\" status={} durationMs={}", operation, response.getStatus(), durationMs);
            }
            MDC.remove(MDC_REQUEST_ID);
            MDC.remove(MDC_OPERATION);
        }
    }

    private static String resolveRequestId(String incoming) {
        if (incoming != null && incoming.matches("[A-Za-z0-9_-]{4,36}")) {
            return incoming;
        }
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
