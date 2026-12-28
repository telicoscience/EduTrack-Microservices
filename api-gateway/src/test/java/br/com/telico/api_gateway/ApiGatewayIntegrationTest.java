package br.com.telico.api_gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpServer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ApiGatewayIntegrationTest {

    private static HttpServer mockDownstream;
    private static int mockPort;
    private static int unusedPort;

    @Autowired
    private TestRestTemplate restTemplate;

    @BeforeAll
    static void startMockDownstream() throws IOException {
        mockDownstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockPort = mockDownstream.getAddress().getPort();
        mockDownstream.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            String body = """
                    {"forwardedPath":"%s","query":"%s","authHeader":"%s"}
                    """.formatted(
                    path,
                    query != null ? query : "",
                    auth != null ? auth : ""
            ).trim();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        mockDownstream.start();

        // Reserve and immediately release a port to simulate an unreachable downstream service
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            unusedPort = socket.getLocalPort();
        }
    }

    @AfterAll
    static void stopMockDownstream() {
        if (mockDownstream != null) {
            mockDownstream.stop(0);
        }
    }

    @DynamicPropertySource
    static void configureTargets(DynamicPropertyRegistry registry) {
        String base = "http://127.0.0.1:" + mockPort;
        registry.add("services.identity.base-url", () -> base);
        registry.add("services.student.base-url", () -> base);
        registry.add("services.classroom.base-url", () -> base);
        registry.add("services.activity.base-url", () -> base);
        registry.add("services.grade.base-url", () -> base);
        // Point notification-service to an unused port to verify graceful 503 handling
        registry.add("services.notification.base-url", () -> "http://127.0.0.1:" + unusedPort);
    }

    @Test
    void shouldExposeGatewayHealthAndRoutesWithSecurityHeaders() {
        ResponseEntity<Map> health = restTemplate.getForEntity("/gateway/health", Map.class);
        assertEquals(HttpStatus.OK, health.getStatusCode());
        assertEquals("UP", health.getBody().get("status"));
        assertEquals("api-gateway", health.getBody().get("service"));
        assertEquals(6, health.getBody().get("routeCount"));
        assertEquals("nosniff", health.getHeaders().getFirst("X-Content-Type-Options"));
        assertEquals("DENY", health.getHeaders().getFirst("X-Frame-Options"));
        assertEquals("no-referrer", health.getHeaders().getFirst("Referrer-Policy"));
        assertNotNull(health.getHeaders().getFirst("X-Correlation-Id"));

        ResponseEntity<String> routes = restTemplate.getForEntity("/gateway/routes", String.class);
        assertEquals(HttpStatus.OK, routes.getStatusCode());
        assertTrue(routes.getBody().contains("identity-service"));
        assertTrue(routes.getBody().contains("notification-service"));
    }

    @Test
    void shouldRouteAllApiPrefixesStripApiSegmentAndForwardBearerAuthorization() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer test-jwt-token");
        headers.set("X-Correlation-Id", "corr-12345");
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        Map<String, String> expectedRoutes = Map.ofEntries(
                Map.entry("/api/auth/health", "/auth/health"),
                Map.entry("/api/students/10", "/students/10"),
                Map.entry("/api/guardians/me/students", "/guardians/me/students"),
                Map.entry("/api/classrooms", "/classrooms"),
                Map.entry("/api/classrooms/1/enrollments", "/classrooms/1/enrollments"),
                Map.entry("/api/teachers/me/assignments", "/teachers/me/assignments"),
                Map.entry("/api/calendar-events", "/calendar-events"),
                Map.entry("/api/attendance/assignments/1/grid", "/attendance/assignments/1/grid"),
                Map.entry("/api/lesson-journals/assignments/1", "/lesson-journals/assignments/1"),
                Map.entry("/api/bncc-skills", "/bncc-skills"),
                Map.entry("/api/teaching-plans", "/teaching-plans"),
                Map.entry("/api/diary-closures/reminders/me", "/diary-closures/reminders/me"),
                Map.entry("/api/reports/assignments/1/diary", "/reports/assignments/1/diary"),
                Map.entry("/api/activities/5", "/activities/5"),
                Map.entry("/api/grades", "/grades"),
                Map.entry("/api/report-cards/student/10", "/report-cards/student/10"),
                Map.entry("/api/analytics/overview", "/analytics/overview")
        );

        for (Map.Entry<String, String> entry : expectedRoutes.entrySet()) {
            ResponseEntity<Map> response = restTemplate.exchange(
                    entry.getKey(), HttpMethod.GET, entity, Map.class
            );
            assertEquals(HttpStatus.OK, response.getStatusCode(), "Failed route: " + entry.getKey());
            assertEquals(entry.getValue(), response.getBody().get("forwardedPath"));
            assertEquals("Bearer test-jwt-token", response.getBody().get("authHeader"));
            assertEquals("corr-12345", response.getHeaders().getFirst("X-Correlation-Id"));
        }
    }

    @Test
    void shouldAddHstsHeaderWhenForwardedOverHttps() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Forwarded-Proto", "https");
        ResponseEntity<Map> response = restTemplate.exchange(
                "/gateway/health", HttpMethod.GET, new HttpEntity<>(headers), Map.class
        );
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("max-age=31536000; includeSubDomains", response.getHeaders().getFirst("Strict-Transport-Security"));
    }

    @Test
    void shouldReturnStructured503WhenDownstreamServiceIsUnavailable() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/api/notifications", Map.class);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals(503, response.getBody().get("status"));
        assertTrue(response.getBody().get("message").toString().contains("notification-service"));
    }
}
