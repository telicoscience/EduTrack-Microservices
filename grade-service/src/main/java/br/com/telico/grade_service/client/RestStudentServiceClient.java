package br.com.telico.grade_service.client;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import br.com.telico.grade_service.exception.ExternalServiceUnavailableException;
import br.com.telico.grade_service.exception.ResourceNotFoundException;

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
                .build();
    }

    RestStudentServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public StudentSummary getStudent(Long studentId) {
        try {
            StudentSummary body = restClient.get()
                    .uri("/students/{id}", studentId)
                    .retrieve()
                    .body(StudentSummary.class);
            if (body == null) {
                throw new ExternalServiceUnavailableException(
                        "student-service returned empty response while validating student " + studentId
                );
            }
            return body;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new ResourceNotFoundException("Student", studentId);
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
}
