package br.com.telico.activity_service.client;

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

import br.com.telico.activity_service.exception.ExternalServiceUnavailableException;
import br.com.telico.activity_service.exception.ResourceNotFoundException;
import br.com.telico.activity_service.security.AuthenticatedUser;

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
    public ClassroomSummary getClassroom(Long classroomId) {
        return fetchResource("/classrooms/{id}", classroomId, "Classroom", ClassroomSummary.class);
    }

    @Override
    public SubjectSummary getSubject(Long subjectId) {
        return fetchResource("/subjects/{id}", subjectId, "Subject", SubjectSummary.class);
    }

    @Override
    public AcademicPeriodSummary getAcademicPeriod(Long academicPeriodId) {
        return fetchResource("/academic-periods/{id}", academicPeriodId, "AcademicPeriod", AcademicPeriodSummary.class);
    }

    @Override
    public TeachingAssignmentSummary getTeachingAssignment(Long teachingAssignmentId) {
        return fetchResource(
                "/teaching-assignments/{id}",
                teachingAssignmentId,
                "TeachingAssignment",
                TeachingAssignmentSummary.class
        );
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
                            + " while resolving teacher assignments",
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new ExternalServiceUnavailableException(
                    "classroom-service is currently unavailable; unable to verify teacher assignments",
                    ex
            );
        }
    }

    private <T> T fetchResource(String uri, Long id, String resourceName, Class<T> responseType) {
        try {
            T body = restClient.get()
                    .uri(uri, id)
                    .retrieve()
                    .body(responseType);
            if (body == null) {
                throw new ExternalServiceUnavailableException(
                        "classroom-service returned empty response while validating " + resourceName + " " + id
                );
            }
            return body;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new ResourceNotFoundException(resourceName, id);
            }
            if (ex.getStatusCode().value() == HttpStatus.FORBIDDEN.value()) {
                throw new AccessDeniedException("Not permitted to access " + resourceName + " " + id);
            }
            throw new ExternalServiceUnavailableException(
                    "classroom-service returned unexpected status " + ex.getStatusCode().value()
                            + " while validating " + resourceName + " " + id,
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new ExternalServiceUnavailableException(
                    "classroom-service is currently unavailable; unable to validate " + resourceName + " " + id,
                    ex
            );
        }
    }
}
