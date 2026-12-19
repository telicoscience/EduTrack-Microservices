package br.com.telico.activity_service.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import br.com.telico.activity_service.client.ClassroomServiceClient.AcademicPeriodSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.ClassroomSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.SubjectSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.activity_service.exception.ExternalServiceUnavailableException;
import br.com.telico.activity_service.exception.ResourceNotFoundException;

public class RestClassroomServiceClientTest {

    private MockRestServiceServer server;
    private RestClassroomServiceClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8082");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new RestClassroomServiceClient(builder.build());
    }

    @Test
    void shouldFetchClassroomSubjectPeriodAndAssignment() {
        server.expect(requestTo("http://localhost:8082/classrooms/1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"id\":1,\"name\":\"A\",\"grade\":\"8th\",\"schoolYear\":2026,\"shift\":\"Morning\"}",
                        MediaType.APPLICATION_JSON
                ));
        server.expect(requestTo("http://localhost:8082/subjects/2"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"id\":2,\"code\":\"MAT-101\",\"name\":\"Math\",\"active\":true}",
                        MediaType.APPLICATION_JSON
                ));
        server.expect(requestTo("http://localhost:8082/academic-periods/3"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"id\":3,\"code\":\"2026-S1\",\"name\":\"1st Sem\",\"schoolYear\":2026,\"startDate\":\"2026-02-01\",\"endDate\":\"2026-06-30\",\"status\":\"ACTIVE\"}",
                        MediaType.APPLICATION_JSON
                ));
        server.expect(requestTo("http://localhost:8082/teaching-assignments/4"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"id\":4,\"teacherId\":9,\"classroomId\":1,\"subjectId\":2,\"academicPeriodId\":3,\"status\":\"ACTIVE\"}",
                        MediaType.APPLICATION_JSON
                ));

        ClassroomSummary classroom = client.getClassroom(1L);
        SubjectSummary subject = client.getSubject(2L);
        AcademicPeriodSummary period = client.getAcademicPeriod(3L);
        TeachingAssignmentSummary assignment = client.getTeachingAssignment(4L);

        assertEquals("A", classroom.name());
        assertEquals("MAT-101", subject.code());
        assertEquals(LocalDate.of(2026, 2, 1), period.startDate());
        assertEquals(9L, assignment.teacherId());
        server.verify();
    }

    @Test
    void shouldThrowResourceNotFoundOn404() {
        server.expect(requestTo("http://localhost:8082/classrooms/999"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(ResourceNotFoundException.class, () -> client.getClassroom(999L));
        server.verify();
    }

    @Test
    void shouldThrowExternalServiceUnavailableOn5xx() {
        server.expect(requestTo("http://localhost:8082/academic-periods/3"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        assertThrows(ExternalServiceUnavailableException.class, () -> client.getAcademicPeriod(3L));
        server.verify();
    }

    @Test
    void shouldThrowExternalServiceUnavailableOnConnectionFailure() {
        server.expect(requestTo("http://localhost:8082/subjects/2"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(request -> {
                    throw new IOException("Connection refused");
                });

        assertThrows(ExternalServiceUnavailableException.class, () -> client.getSubject(2L));
        server.verify();
    }
}
