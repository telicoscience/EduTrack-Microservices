package br.com.telico.api_gateway.config;

import java.net.ConnectException;
import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.RequestPredicate;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

@Configuration
public class GatewayRoutesConfig {

    private static final Logger log = LoggerFactory.getLogger(GatewayRoutesConfig.class);

    @Bean
    public RouterFunction<ServerResponse> eduTrackRoutes(
            @Value("${services.identity.base-url:http://localhost:8085}") String identityUrl,
            @Value("${services.student.base-url:http://localhost:8081}") String studentUrl,
            @Value("${services.classroom.base-url:http://localhost:8082}") String classroomUrl,
            @Value("${services.activity.base-url:http://localhost:8083}") String activityUrl,
            @Value("${services.grade.base-url:http://localhost:8084}") String gradeUrl,
            @Value("${services.notification.base-url:http://localhost:8086}") String notificationUrl
    ) {
        RouterFunction<ServerResponse> identityRoute = buildServiceRoute(
                "identity-service",
                identityUrl,
                anyPath("/api/auth", "/api/auth/**")
        );

        RouterFunction<ServerResponse> studentRoute = buildServiceRoute(
                "student-service",
                studentUrl,
                anyPath(
                        "/api/students", "/api/students/**",
                        "/api/guardians", "/api/guardians/**",
                        "/api/guardian-relationships", "/api/guardian-relationships/**"
                )
        );

        RouterFunction<ServerResponse> classroomRoute = buildServiceRoute(
                "classroom-service",
                classroomUrl,
                anyPath(
                        "/api/classrooms", "/api/classrooms/**",
                        "/api/subjects", "/api/subjects/**",
                        "/api/academic-periods", "/api/academic-periods/**",
                        "/api/teachers", "/api/teachers/**",
                        "/api/teaching-assignments", "/api/teaching-assignments/**",
                        "/api/enrollments", "/api/enrollments/**",
                        "/api/calendar-events", "/api/calendar-events/**",
                        "/api/attendance", "/api/attendance/**",
                        "/api/lesson-journals", "/api/lesson-journals/**",
                        "/api/bncc-skills", "/api/bncc-skills/**",
                        "/api/teaching-plans", "/api/teaching-plans/**",
                        "/api/diary-closures", "/api/diary-closures/**",
                        "/api/reports", "/api/reports/**"
                )
        );

        RouterFunction<ServerResponse> activityRoute = buildServiceRoute(
                "activity-service",
                activityUrl,
                anyPath("/api/activities", "/api/activities/**")
        );

        RouterFunction<ServerResponse> gradeRoute = buildServiceRoute(
                "grade-service",
                gradeUrl,
                anyPath(
                        "/api/grades", "/api/grades/**",
                        "/api/grading-policies", "/api/grading-policies/**",
                        "/api/report-cards", "/api/report-cards/**",
                        "/api/analytics", "/api/analytics/**"
                )
        );

        RouterFunction<ServerResponse> notificationRoute = buildServiceRoute(
                "notification-service",
                notificationUrl,
                anyPath("/api/notifications", "/api/notifications/**")
        );

        return identityRoute
                .and(studentRoute)
                .and(classroomRoute)
                .and(activityRoute)
                .and(gradeRoute)
                .and(notificationRoute);
    }

    private RequestPredicate anyPath(String... patterns) {
        RequestPredicate combined = RequestPredicates.path(patterns[0]);
        for (int i = 1; i < patterns.length; i++) {
            combined = combined.or(RequestPredicates.path(patterns[i]));
        }
        return combined;
    }

    private RouterFunction<ServerResponse> buildServiceRoute(
            String serviceName,
            String baseUrl,
            RequestPredicate predicate
    ) {
        return GatewayRouterFunctions.route(serviceName)
                .route(predicate, HandlerFunctions.http())
                .before(BeforeFilterFunctions.uri(URI.create(baseUrl)))
                .before(BeforeFilterFunctions.stripPrefix(1))
                .filter(handleDownstreamUnavailable(serviceName))
                .build();
    }

    private HandlerFilterFunction<ServerResponse, ServerResponse> handleDownstreamUnavailable(String serviceName) {
        return (request, next) -> {
            try {
                return next.handle(request);
            } catch (ResourceAccessException ex) {
                return unavailableResponse(serviceName, request.path(), ex);
            } catch (Exception ex) {
                if (hasCause(ex, ConnectException.class) || hasCause(ex, ResourceAccessException.class)) {
                    return unavailableResponse(serviceName, request.path(), ex);
                }
                throw ex;
            }
        };
    }

    private ServerResponse unavailableResponse(String serviceName, String path, Exception ex) {
        log.warn("Downstream {} unreachable for path {}: {}", serviceName, path, ex.getMessage());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        body.put("error", HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
        body.put("message", "Downstream service '" + serviceName + "' is temporarily unavailable");
        body.put("path", path);
        return ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }

    private boolean hasCause(Throwable throwable, Class<? extends Throwable> target) {
        Throwable current = throwable;
        while (current != null) {
            if (target.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
