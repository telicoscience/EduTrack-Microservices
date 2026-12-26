package br.com.telico.student_service.integration;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.ObjectMapper;

public final class TestJwtFactory {

    public static final String TEST_SECRET = "edutrack-dev-jwt-secret-change-in-production-min-32-bytes";
    public static final String TEST_ISSUER = "edutrack-identity-service";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private TestJwtFactory() {
    }

    public static String bearer(String userId, String email, String name, String role, Long linkedEntityId) {
        return "Bearer " + token(userId, email, name, role, linkedEntityId);
    }

    public static String token(String userId, String email, String name, String role, Long linkedEntityId) {
        try {
            Instant now = Instant.now();
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sub", userId);
            payload.put("email", email);
            payload.put("name", name);
            payload.put("role", role);
            if (linkedEntityId != null) {
                payload.put("linkedEntityId", linkedEntityId);
            }
            payload.put("iss", TEST_ISSUER);
            payload.put("iat", now.getEpochSecond());
            payload.put("exp", now.plusSeconds(3600).getEpochSecond());

            String input = ENCODER.encodeToString(MAPPER.writeValueAsBytes(header))
                    + "." + ENCODER.encodeToString(MAPPER.writeValueAsBytes(payload));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(TEST_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String sig = ENCODER.encodeToString(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
            return input + "." + sig;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static String managerBearer() {
        return bearer("1", "manager@edutrack.local", "Coord. Marina", "MANAGER", null);
    }
}
