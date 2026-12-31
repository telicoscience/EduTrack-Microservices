package br.com.telico.identity_service.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.identity_service.model.UserAccount;

@Component
public class JwtTokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;
    private final byte[] secretBytes;
    private final String issuer;
    private final long expirationSeconds;

    public JwtTokenService(
            ObjectMapper objectMapper,
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.issuer:edutrack-identity-service}") String issuer,
            @Value("${app.jwt.expiration-seconds:3600}") long expirationSeconds
    ) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("app.jwt.secret must be at least 32 bytes long");
        }
        this.objectMapper = objectMapper;
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.issuer = issuer;
        this.expirationSeconds = expirationSeconds;
    }

    public IssuedToken issueToken(UserAccount user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(expirationSeconds);

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", String.valueOf(user.getId()));
        payload.put("email", user.getEmail());
        payload.put("name", user.getFullName());
        payload.put("role", user.getRole().name());
        if (user.getLinkedEntityId() != null) {
            payload.put("linkedEntityId", user.getLinkedEntityId());
        }
        if (user.getSchoolCode() != null && !user.getSchoolCode().isBlank()) {
            payload.put("schoolCode", user.getSchoolCode());
        }
        payload.put("iss", issuer);
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());

        try {
            String encodedHeader = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(header));
            String encodedPayload = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = encodedHeader + "." + encodedPayload;
            String signature = URL_ENCODER.encodeToString(sign(signingInput));
            return new IssuedToken(signingInput + "." + signature, expirationSeconds, expiresAt);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to issue JWT token", ex);
        }
    }

    public Optional<AuthenticatedUser> verify(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSignature = sign(signingInput);
            byte[] providedSignature = URL_DECODER.decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSignature, providedSignature)) {
                return Optional.empty();
            }

            Map<String, Object> header = objectMapper.readValue(URL_DECODER.decode(parts[0]), MAP_TYPE);
            if (!"HS256".equals(header.get("alg"))) {
                return Optional.empty();
            }

            Map<String, Object> claims = objectMapper.readValue(URL_DECODER.decode(parts[1]), MAP_TYPE);
            if (!issuer.equals(claims.get("iss"))) {
                return Optional.empty();
            }

            Number exp = (Number) claims.get("exp");
            if (exp == null || Instant.now().getEpochSecond() >= exp.longValue()) {
                return Optional.empty();
            }

            Number iat = (Number) claims.get("iat");
            Instant issuedAt = iat != null ? Instant.ofEpochSecond(iat.longValue()) : null;

            String sub = stringClaim(claims.get("sub"));
            String email = stringClaim(claims.get("email"));
            String name = stringClaim(claims.get("name"));
            String role = stringClaim(claims.get("role"));
            Long linkedEntityId = claims.get("linkedEntityId") instanceof Number n ? n.longValue() : null;
            String schoolCode = stringClaim(claims.get("schoolCode"));

            if (sub == null || email == null || role == null) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedUser(sub, email, name, role, linkedEntityId, schoolCode, issuedAt, token));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private byte[] sign(String input) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
        return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
    }

    private String stringClaim(Object value) {
        if (value == null) {
            return null;
        }
        String s = value.toString().trim();
        return s.isEmpty() ? null : s;
    }

    public record IssuedToken(String token, long expiresIn, Instant expiresAt) {}
}
