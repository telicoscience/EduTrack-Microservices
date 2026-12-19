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
public class RestActivityServiceClient implements ActivityServiceClient {

    private final RestClient restClient;

    @Autowired
    public RestActivityServiceClient(
            RestClient.Builder builder,
            @Value("${services.activity.base-url:http://localhost:8083}") String baseUrl,
            @Value("${services.activity.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${services.activity.read-timeout-ms:3000}") int readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    RestActivityServiceClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public ActivitySummary getActivity(Long activityId) {
        try {
            ActivitySummary body = restClient.get()
                    .uri("/activities/{id}", activityId)
                    .retrieve()
                    .body(ActivitySummary.class);
            if (body == null) {
                throw new ExternalServiceUnavailableException(
                        "activity-service returned empty response while validating activity " + activityId
                );
            }
            return body;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new ResourceNotFoundException("Activity", activityId);
            }
            throw new ExternalServiceUnavailableException(
                    "activity-service returned unexpected status " + ex.getStatusCode().value()
                            + " while validating activity " + activityId,
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new ExternalServiceUnavailableException(
                    "activity-service is currently unavailable; unable to validate activity " + activityId,
                    ex
            );
        }
    }
}
