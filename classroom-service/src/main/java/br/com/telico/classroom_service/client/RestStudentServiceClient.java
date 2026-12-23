package br.com.telico.classroom_service.client;

import java.time.Duration;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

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

import br.com.telico.classroom_service.exception.ExternalServiceUnavailableException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.security.AuthenticatedUser;

@Component
public class RestStudentServiceClient implements StudentServiceClient {

    private final RestClient restClient;

    @Autowired
    public RestStudentServiceClient(
            RestClient.Builder builder,
            @Value("${services.student.base-url:http://localhost:8081}") String baseUrl,
            @Value("${services.student.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${services.student.read-timeout-ms:3000}") int readTimeoutMs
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

    RestStudentServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public void verifyStudentExists(Long studentId) {
        try {
            restClient.get()
                    .uri("/students/{id}", studentId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new ResourceNotFoundException("Student", studentId);
            }
            if (ex.getStatusCode().value() == HttpStatus.FORBIDDEN.value()) {
                throw new AccessDeniedException("Not permitted to access student " + studentId);
            }
            throw new ExternalServiceUnavailableException(
                    "student-service returned unexpected status " + ex.getStatusCode().value()
                            + " while validating student " + studentId,
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new ExternalServiceUnavailableException(
                    "student-service is currently unavailable; unable to validate student " + studentId,
                    ex
            );
        }
    }

    @Override
    public Long getCurrentStudentId() {
        try {
            StudentIdPayload body = restClient.get()
                    .uri("/students/me")
                    .retrieve()
                    .body(StudentIdPayload.class);
            if (body == null || body.id() == null) {
                throw new AccessDeniedException("Student identity is not linked to a student profile");
            }
            return body.id();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.FORBIDDEN.value()
                    || ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new AccessDeniedException("Student identity is not authorized");
            }
            throw new ExternalServiceUnavailableException(
                    "student-service returned unexpected status " + ex.getStatusCode().value()
                            + " while resolving current student",
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new ExternalServiceUnavailableException(
                    "student-service is currently unavailable; unable to resolve student identity",
                    ex
            );
        }
    }

    @Override
    public Set<Long> getCurrentGuardianActiveStudentIds() {
        try {
            GuardianDependentPayload[] body = restClient.get()
                    .uri("/guardians/me/students")
                    .retrieve()
                    .body(GuardianDependentPayload[].class);
            if (body == null) {
                return Set.of();
            }
            return Arrays.stream(body)
                    .map(GuardianDependentPayload::studentId)
                    .collect(Collectors.toSet());
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.FORBIDDEN.value()) {
                throw new AccessDeniedException("Guardian is not active or not authorized");
            }
            throw new ExternalServiceUnavailableException(
                    "student-service returned unexpected status " + ex.getStatusCode().value()
                            + " while resolving guardian dependents",
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new ExternalServiceUnavailableException(
                    "student-service is currently unavailable; unable to verify guardian relationships",
                    ex
            );
        }
    }

    private record StudentIdPayload(Long id) {
    }

    private record GuardianDependentPayload(Long studentId) {
    }
}
