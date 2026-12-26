package br.com.telico.classroom_service.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import br.com.telico.classroom_service.exception.ExternalServiceUnavailableException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;

public class RestStudentServiceClientTest {

    private MockRestServiceServer server;
    private RestStudentServiceClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8081");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new RestStudentServiceClient(builder.build());
    }

    @Test
    void shouldSucceedWhenStudentExists() {
        server.expect(requestTo("http://localhost:8081/students/10"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":10,\"name\":\"Ana\"}", MediaType.APPLICATION_JSON));

        assertDoesNotThrow(() -> client.verifyStudentExists(10L));
        server.verify();
    }

    @Test
    void shouldThrowResourceNotFoundWhenStudentReturns404() {
        server.expect(requestTo("http://localhost:8081/students/999"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(ResourceNotFoundException.class, () -> client.verifyStudentExists(999L));
        server.verify();
    }

    @Test
    void shouldThrowExternalServiceUnavailableOn5xx() {
        server.expect(requestTo("http://localhost:8081/students/10"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        assertThrows(ExternalServiceUnavailableException.class, () -> client.verifyStudentExists(10L));
        server.verify();
    }

    @Test
    void shouldThrowExternalServiceUnavailableOnConnectionFailure() {
        server.expect(requestTo("http://localhost:8081/students/10"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(request -> {
                    throw new IOException("Connection refused");
                });

        assertThrows(ExternalServiceUnavailableException.class, () -> client.verifyStudentExists(10L));
        server.verify();
    }
}
