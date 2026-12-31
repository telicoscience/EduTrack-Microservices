package br.com.telico.identity_service.config;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

/**
 * Fail-fast guard preventing development secrets, demo account seeding, or wildcard/localhost CORS
 * from ever booting under staging or prod profiles (Sprint 25 — Issue #69).
 */
@Component
public class ProductionSecurityProfileGuard {

    public static final String KNOWN_DEV_JWT_SECRET =
            "edutrack-dev-jwt-secret-change-in-production-min-32-bytes";

    private final Environment environment;
    private final String jwtSecret;
    private final boolean bootstrapDemoUsers;
    private final String corsAllowedOrigins;

    public ProductionSecurityProfileGuard(
            Environment environment,
            @Value("${app.jwt.secret:}") String jwtSecret,
            @Value("${app.security.bootstrap-demo-users:false}") boolean bootstrapDemoUsers,
            @Value("${app.cors.allowed-origins:}") String corsAllowedOrigins
    ) {
        this.environment = environment;
        this.jwtSecret = jwtSecret;
        this.bootstrapDemoUsers = bootstrapDemoUsers;
        this.corsAllowedOrigins = corsAllowedOrigins;
    }

    @PostConstruct
    public void validate() {
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        boolean isStaging = environment.acceptsProfiles(Profiles.of("staging"));
        if (!isProd && !isStaging) {
            return;
        }

        if (jwtSecret == null || jwtSecret.isBlank()
                || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32
                || KNOWN_DEV_JWT_SECRET.equals(jwtSecret)) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET must be set to a unique 32+ byte external secret in staging/prod profiles");
        }

        if (isProd && bootstrapDemoUsers) {
            throw new IllegalStateException(
                    "app.security.bootstrap-demo-users must be false in the prod profile");
        }

        if (isProd) {
            if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()) {
                throw new IllegalStateException(
                        "APP_CORS_ALLOWED_ORIGINS must be explicitly configured with HTTPS origins in prod");
            }
            boolean hasUnsafeOrigin = Arrays.stream(corsAllowedOrigins.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .anyMatch(origin -> {
                        String lower = origin.toLowerCase(Locale.ROOT);
                        return "*".equals(lower)
                                || lower.contains("localhost")
                                || lower.contains("127.0.0.1")
                                || !lower.startsWith("https://");
                    });
            if (hasUnsafeOrigin) {
                throw new IllegalStateException(
                        "APP_CORS_ALLOWED_ORIGINS in prod must only contain explicit https:// origins (no localhost or *)");
            }
        }
    }
}
