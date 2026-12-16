package br.com.telico.student_service.service;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class EnrollmentDirectory {
    private final RestClient client;

    public EnrollmentDirectory(RestClient.Builder builder, @Value("${services.classroom.url}") String baseUrl) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    public void requireNoActiveEnrollment(Long studentId) {
        Boolean active;
        try {
            active = client.get().uri("/enrollments/active?studentId={id}", studentId)
                    .retrieve().body(Boolean.class);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cannot verify enrollment.", e);
        }
        if (active == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cannot verify enrollment.");
        }
        if (active) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Withdraw the student before deletion.");
        }
    }
}
