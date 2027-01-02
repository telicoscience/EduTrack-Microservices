package br.com.telico.notification_service.observability;

import java.time.Instant;
import java.util.Map;
import java.util.regex.Pattern;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.LayoutBase;

/**
 * Structured single-line JSON Logback layout with correlation/trace MDC fields
 * and deterministic PII redaction (Sprint 27 — #81).
 */
public class StructuredJsonLogLayout extends LayoutBase<ILoggingEvent> {

    private static final Pattern BEARER_PATTERN =
            Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern JWT_PATTERN =
            Pattern.compile("eyJ[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+");
    private static final Pattern CPF_FORMATTED_PATTERN =
            Pattern.compile("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b");
    private static final Pattern CPF_DIGITS_PATTERN =
            Pattern.compile("\\b\\d{11}\\b");
    private static final Pattern SECRET_KV_PATTERN =
            Pattern.compile("(?i)(password|passwordHash|secret|refreshToken|accessToken|token)\\s*[=:]\\s*[^\\s,;}\"']+");
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b");

    private String service = "notification-service";
    private String env = "local";

    public void setService(String service) {
        if (service != null && !service.isBlank()) {
            this.service = service.trim();
        }
    }

    public void setEnv(String env) {
        if (env != null && !env.isBlank()) {
            this.env = env.trim();
        }
    }

    @Override
    public String doLayout(ILoggingEvent event) {
        Map<String, String> mdc = event.getMDCPropertyMap();
        String correlationId = mdc != null ? mdc.getOrDefault("correlationId", "") : "";
        String traceId = mdc != null ? mdc.getOrDefault("traceId", "") : "";
        String spanId = mdc != null ? mdc.getOrDefault("spanId", "") : "";
        String redactedMessage = redactPii(event.getFormattedMessage());

        StringBuilder sb = new StringBuilder(256);
        sb.append('{');
        appendField(sb, "timestamp", Instant.ofEpochMilli(event.getTimeStamp()).toString(), false);
        appendField(sb, "level", event.getLevel() != null ? event.getLevel().toString() : "INFO", true);
        appendField(sb, "service", service, true);
        appendField(sb, "env", env, true);
        appendField(sb, "logger", event.getLoggerName(), true);
        appendField(sb, "thread", event.getThreadName(), true);
        appendField(sb, "correlationId", correlationId, true);
        appendField(sb, "traceId", traceId, true);
        appendField(sb, "spanId", spanId, true);
        appendField(sb, "message", redactedMessage, true);

        IThrowableProxy throwable = event.getThrowableProxy();
        if (throwable != null) {
            String err = throwable.getClassName()
                    + (throwable.getMessage() != null ? ": " + redactPii(throwable.getMessage()) : "");
            appendField(sb, "exception", err, true);
        }
        sb.append("}\n");
        return sb.toString();
    }

    public static String redactPii(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        String sanitized = BEARER_PATTERN.matcher(input).replaceAll("Bearer [REDACTED]");
        sanitized = JWT_PATTERN.matcher(sanitized).replaceAll("[REDACTED_JWT]");
        sanitized = CPF_FORMATTED_PATTERN.matcher(sanitized).replaceAll("***.***.***-**");
        sanitized = CPF_DIGITS_PATTERN.matcher(sanitized).replaceAll("[REDACTED_CPF]");
        sanitized = SECRET_KV_PATTERN.matcher(sanitized).replaceAll("$1=[REDACTED]");
        sanitized = EMAIL_PATTERN.matcher(sanitized).replaceAll("[REDACTED_EMAIL]");
        return sanitized;
    }

    private static void appendField(StringBuilder sb, String key, String value, boolean comma) {
        if (comma) {
            sb.append(',');
        }
        sb.append('"').append(key).append("\":\"");
        appendJsonEscaped(sb, value == null ? "" : value);
        sb.append('"');
    }

    private static void appendJsonEscaped(StringBuilder sb, String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
    }
}
