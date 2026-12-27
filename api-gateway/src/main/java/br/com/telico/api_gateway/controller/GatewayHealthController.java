package br.com.telico.api_gateway.controller;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/gateway")
public class GatewayHealthController {

    private final Map<String, String> serviceTargets;

    public GatewayHealthController(
            @Value("${services.identity.base-url:http://localhost:8085}") String identityUrl,
            @Value("${services.student.base-url:http://localhost:8081}") String studentUrl,
            @Value("${services.classroom.base-url:http://localhost:8082}") String classroomUrl,
            @Value("${services.activity.base-url:http://localhost:8083}") String activityUrl,
            @Value("${services.grade.base-url:http://localhost:8084}") String gradeUrl,
            @Value("${services.notification.base-url:http://localhost:8086}") String notificationUrl
    ) {
        Map<String, String> targets = new LinkedHashMap<>();
        targets.put("identity-service", identityUrl);
        targets.put("student-service", studentUrl);
        targets.put("classroom-service", classroomUrl);
        targets.put("activity-service", activityUrl);
        targets.put("grade-service", gradeUrl);
        targets.put("notification-service", notificationUrl);
        this.serviceTargets = targets;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "UP");
        response.put("service", "api-gateway");
        response.put("timestamp", Instant.now().toString());
        response.put("routeCount", serviceTargets.size());
        return response;
    }

    @GetMapping("/routes")
    public List<Map<String, Object>> routes() {
        return List.of(
                routeEntry("identity-service", List.of("/api/auth/**"), serviceTargets.get("identity-service")),
                routeEntry("student-service", List.of("/api/students/**", "/api/guardians/**", "/api/guardian-relationships/**"), serviceTargets.get("student-service")),
                routeEntry("classroom-service", List.of("/api/classrooms/**", "/api/subjects/**", "/api/academic-periods/**", "/api/teachers/**", "/api/teaching-assignments/**", "/api/enrollments/**", "/api/calendar-events/**", "/api/attendance/**", "/api/lesson-journals/**", "/api/bncc-skills/**", "/api/teaching-plans/**", "/api/diary-closures/**", "/api/reports/**"), serviceTargets.get("classroom-service")),
                routeEntry("activity-service", List.of("/api/activities/**"), serviceTargets.get("activity-service")),
                routeEntry("grade-service", List.of("/api/grades/**", "/api/grading-policies/**", "/api/report-cards/**", "/api/analytics/**"), serviceTargets.get("grade-service")),
                routeEntry("notification-service", List.of("/api/notifications/**"), serviceTargets.get("notification-service"))
        );
    }

    private Map<String, Object> routeEntry(String service, List<String> prefixes, String target) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("service", service);
        entry.put("prefixes", prefixes);
        entry.put("target", target);
        return entry;
    }
}
