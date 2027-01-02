package br.com.telico.api_gateway.filter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class CorrelationAndSecurityHeadersFilter extends OncePerRequestFilter {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String CORRELATION_ID_MDC_KEY = "correlationId";

    private final boolean hstsEnabled;

    public CorrelationAndSecurityHeadersFilter(
            @Value("${app.security.hsts-enabled:false}") boolean hstsEnabled
    ) {
        this.hstsEnabled = hstsEnabled;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String incoming = sanitizeCorrelationId(request.getHeader(CORRELATION_ID_HEADER));
        String correlationId = incoming != null ? incoming : UUID.randomUUID().toString();

        MDC.put(CORRELATION_ID_MDC_KEY, correlationId);
        response.setHeader(CORRELATION_ID_HEADER, correlationId);
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("X-XSS-Protection", "0");

        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        if (hstsEnabled || request.isSecure() || "https".equalsIgnoreCase(forwardedProto)) {
            response.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        }

        HttpServletRequest downstreamRequest = incoming != null
                ? request
                : new CorrelationHeaderRequestWrapper(request, correlationId);

        try {
            filterChain.doFilter(downstreamRequest, response);
        } finally {
            MDC.remove(CORRELATION_ID_MDC_KEY);
        }
    }

    private String sanitizeCorrelationId(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.replace("\r", "").replace("\n", "").trim();
        if (cleaned.isEmpty() || cleaned.length() > 64) {
            return null;
        }
        return cleaned;
    }

    private static final class CorrelationHeaderRequestWrapper extends HttpServletRequestWrapper {

        private final String correlationId;

        private CorrelationHeaderRequestWrapper(HttpServletRequest request, String correlationId) {
            super(request);
            this.correlationId = correlationId;
        }

        @Override
        public String getHeader(String name) {
            if (CORRELATION_ID_HEADER.equalsIgnoreCase(name)) {
                return correlationId;
            }
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if (CORRELATION_ID_HEADER.equalsIgnoreCase(name)) {
                return Collections.enumeration(Collections.singletonList(correlationId));
            }
            return super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            Set<String> names = new LinkedHashSet<>();
            Enumeration<String> existing = super.getHeaderNames();
            if (existing != null) {
                while (existing.hasMoreElements()) {
                    names.add(existing.nextElement());
                }
            }
            names.add(CORRELATION_ID_HEADER);
            return Collections.enumeration(names);
        }
    }
}
