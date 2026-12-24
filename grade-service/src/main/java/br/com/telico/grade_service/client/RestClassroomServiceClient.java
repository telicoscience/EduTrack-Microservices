package br.com.telico.grade_service.client;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import br.com.telico.grade_service.exception.ExternalServiceUnavailableException;
import br.com.telico.grade_service.security.AuthenticatedUser;

@Component
public class RestClassroomServiceClient implements ClassroomServiceClient {

    private final RestClient restClient;

    @Autowired
    public RestClassroomServiceClient(
            RestClient.Builder builder,
            @Value("${services.classroom.base-url:http://localhost:8082}") String baseUrl,
            @Value("${services.classroom.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${services.classroom.read-timeout-ms:3000}") int readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .requestInterceptor((request, body, execution) -> {
                    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                    if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user && user.rawToken() != null) {
                        request.getHeaders().set(HttpHeaders.AUTHORIZATION, "Bearer " + user.rawToken());
                    }
                    return execution.execute(request, body);
                })
                .build();
    }

    RestClassroomServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public List<TeachingAssignmentSummary> getCurrentTeacherActiveAssignments() {
        try {
            TeachingAssignmentSummary[] body = restClient.get()
                    .uri("/teachers/me/assignments")
                    .retrieve()
                    .body(TeachingAssignmentSummary[].class);
            return body == null ? List.of() : Arrays.asList(body);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.FORBIDDEN.value()) {
                throw new AccessDeniedException("Teacher is not linked to an active teacher record");
            }
            throw new ExternalServiceUnavailableException(
                    "classroom-service returned unexpected status " + ex.getStatusCode().value()
                            + " while verifying teacher assignments",
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new ExternalServiceUnavailableException(
                    "classroom-service is currently unavailable; unable to verify teacher assignments",
                    ex
            );
        }
    }

    @Override
    public boolean hasValidEnrollment(Long studentId, Long classroomId, Long academicPeriodId) {
        try {
            EnrollmentSummary[] body = restClient.get()
                    .uri(uri -> uri.path("/enrollments")
                            .queryParam("studentId", studentId)
                            .queryParam("classroomId", classroomId)
                            .queryParam("academicPeriodId", academicPeriodId)
                            .build())
                    .retrieve()
                    .body(EnrollmentSummary[].class);
            // Preserve the academic history of transferred or completed students.
            return body != null && Arrays.stream(body).anyMatch(enrollment ->
                    studentId.equals(enrollment.studentId())
                            && classroomId.equals(enrollment.classroomId())
                            && academicPeriodId.equals(enrollment.academicPeriodId())
                            && ("ACTIVE".equals(enrollment.status())
                                || "TRANSFERRED".equals(enrollment.status())
                                || "COMPLETED".equals(enrollment.status()))
            );
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.FORBIDDEN.value()) {
                throw new AccessDeniedException("Teacher cannot verify enrollment in the assigned class");
            }
            throw new ExternalServiceUnavailableException(
                    "classroom-service returned unexpected status " + ex.getStatusCode().value()
                            + " while verifying student enrollment", ex);
        } catch (ResourceAccessException ex) {
            throw new ExternalServiceUnavailableException(
                    "classroom-service is currently unavailable; unable to verify student enrollment", ex);
        }
    }
}
