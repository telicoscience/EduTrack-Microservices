package br.com.telico.grade_service.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import br.com.telico.grade_service.exception.ExternalServiceUnavailableException;
import br.com.telico.grade_service.exception.ResourceNotFoundException;

public class GradeClientsTest {

    @Test
    void studentClientShouldHandle200_404_500AndConnectionError() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8081");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestStudentServiceClient client = new RestStudentServiceClient(builder.build());

        server.expect(requestTo("http://localhost:8081/students/1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":1,\"name\":\"Ana\",\"registration\":\"2026-01\",\"status\":\"Active\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost:8081/students/99"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("http://localhost:8081/students/2"))
                .andRespond(withServerError());
        server.expect(requestTo("http://localhost:8081/students/3"))
                .andRespond(req -> {
                    throw new IOException("Connection refused");
                });

        assertEquals("Ana", client.getStudent(1L).name());
        assertThrows(ResourceNotFoundException.class, () -> client.getStudent(99L));
        assertThrows(ExternalServiceUnavailableException.class, () -> client.getStudent(2L));
        assertThrows(ExternalServiceUnavailableException.class, () -> client.getStudent(3L));
        server.verify();
    }

    @Test
    void classroomClientVerifiesEnrollmentScopeAndFailsClosed() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8082");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClassroomServiceClient client = new RestClassroomServiceClient(builder.build());

        String uri = "http://localhost:8082/enrollments?studentId=1&classroomId=2&academicPeriodId=3";
        server.expect(requestTo(uri))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        [{"studentId":1,"classroomId":2,"academicPeriodId":3,"status":"TRANSFERRED"}]
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(uri))
                .andRespond(withSuccess("""
                        [{"studentId":1,"classroomId":2,"academicPeriodId":3,"status":"CANCELLED"},
                         {"studentId":1,"classroomId":9,"academicPeriodId":3,"status":"ACTIVE"}]
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(uri)).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(uri)).andRespond(withServerError());

        assertTrue(client.hasValidEnrollment(1L, 2L, 3L));
        assertFalse(client.hasValidEnrollment(1L, 2L, 3L));
        assertFalse(client.hasValidEnrollment(1L, 2L, 3L));
        assertThrows(ExternalServiceUnavailableException.class, () -> client.hasValidEnrollment(1L, 2L, 3L));
        server.verify();
    }

    @Test
    void activityClientShouldHandle200_404AndConnectionError() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8083");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestActivityServiceClient client = new RestActivityServiceClient(builder.build());

        server.expect(requestTo("http://localhost:8083/activities/10"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"id\":10,\"title\":\"Prova 1\",\"type\":\"EXAM\",\"status\":\"PUBLISHED\",\"classroomId\":1,\"subjectId\":2,\"academicPeriodId\":3,\"maxScore\":10.00,\"weight\":2.00}",
                        MediaType.APPLICATION_JSON
                ));
        server.expect(requestTo("http://localhost:8083/activities/999"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("http://localhost:8083/activities/11"))
                .andRespond(req -> {
                    throw new IOException("Timeout");
                });

        var activity = client.getActivity(10L);
        assertEquals("Prova 1", activity.title());
        assertEquals(new BigDecimal("10.00"), activity.maxScore());
        assertThrows(ResourceNotFoundException.class, () -> client.getActivity(999L));
        assertThrows(ExternalServiceUnavailableException.class, () -> client.getActivity(11L));
        server.verify();
    }
}
