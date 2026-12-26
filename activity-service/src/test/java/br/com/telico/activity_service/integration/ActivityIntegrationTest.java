package br.com.telico.activity_service.integration;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.activity_service.client.ClassroomServiceClient;
import br.com.telico.activity_service.client.ClassroomServiceClient.AcademicPeriodSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.ClassroomSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.SubjectSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.activity_service.exception.ExternalServiceUnavailableException;
import br.com.telico.activity_service.exception.ResourceNotFoundException;
import br.com.telico.activity_service.repository.ActivityRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class ActivityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ActivityRepository activityRepository;

    @MockitoBean
    private ClassroomServiceClient classroomServiceClient;

    @BeforeEach
    void setUp() {
        activityRepository.deleteAll();

        when(classroomServiceClient.getClassroom(1L)).thenReturn(
                new ClassroomSummary(1L, "A", "8th Grade", 2026, "Morning", "SCH-01")
        );
        when(classroomServiceClient.getSubject(2L)).thenReturn(
                new SubjectSummary(2L, "MAT-101", "Mathematics", true)
        );
        when(classroomServiceClient.getAcademicPeriod(3L)).thenReturn(
                new AcademicPeriodSummary(
                        3L, "2026-S1", "1st Semester", 2026,
                        LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), "ACTIVE"
                )
        );
        when(classroomServiceClient.getTeachingAssignment(4L)).thenReturn(
                new TeachingAssignmentSummary(4L, 10L, 1L, 2L, 3L, "ACTIVE")
        );
    }

    @Test
    void shouldManageFullActivityLifecycleFiltersAndCancellationReScheduling() throws Exception {
        String payload = """
                {
                  "title": "Prova Bimestral 1",
                  "description": "Equações e funções",
                  "type": "EXAM",
                  "classroomId": 1,
                  "subjectId": 2,
                  "academicPeriodId": 3,
                  "teachingAssignmentId": 4,
                  "maxScore": 10.00,
                  "weight": 2.00,
                  "dueDate": "2026-04-15",
                  "dueTime": "08:30:00"
                }
                """;

        String manager = TestJwtFactory.managerBearer();
        MvcResult created = mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.type").value("EXAM"))
                .andExpect(jsonPath("$.maxScore").value(10.00))
                .andExpect(jsonPath("$.weight").value(2.00))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Filter by classroom and by assignment
        mockMvc.perform(get("/activities/classroom/1?type=EXAM")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/activities/assignment/4")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Update draft and publish
        mockMvc.perform(put("/activities/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.replace("Equações e funções", "Equações lineares")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Equações lineares"));

        mockMvc.perform(patch("/activities/{id}/status", id)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "PUBLISHED" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        // Cancel activity -> releases unique active key while preserving record
        mockMvc.perform(delete("/activities/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isNoContent());

        // Re-scheduling with same title & dueDate now succeeds
        mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());

        // History contains both CANCELLED and new DRAFT
        mockMvc.perform(get("/activities/classroom/1")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void shouldPreventDuplicateScheduledActivitiesUnderConcurrency() throws Exception {
        String payload = """
                {
                  "title": "Trabalho em Grupo",
                  "type": "PROJECT",
                  "classroomId": 1,
                  "subjectId": 2,
                  "academicPeriodId": 3,
                  "maxScore": 10.00,
                  "dueDate": "2026-05-10"
                }
                """;

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Integer> task = () -> {
                gate.await();
                return mockMvc.perform(post("/activities")
                                .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn().getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }
        gate.countDown();

        int created = 0;
        int conflicts = 0;
        for (Future<Integer> f : futures) {
            int status = f.get();
            if (status == 201) {
                created++;
            } else if (status == 409) {
                conflicts++;
            }
        }
        pool.shutdown();

        assertEquals(1, created);
        assertEquals(threads - 1, conflicts);
    }

    @Test
    void shouldHandleValidation400MissingReference404AndClassroomUnavailable503() throws Exception {
        // Validation errors -> 400
        mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "", "maxScore": 0, "classroomId": -1 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.fields.title").exists())
                .andExpect(jsonPath("$.fields.maxScore").exists());

        // Missing classroom -> 404
        when(classroomServiceClient.getClassroom(999L)).thenThrow(new ResourceNotFoundException("Classroom", 999L));
        mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Quiz 1",
                                  "type": "QUIZ",
                                  "classroomId": 999,
                                  "subjectId": 2,
                                  "academicPeriodId": 3,
                                  "maxScore": 5.00,
                                  "dueDate": "2026-03-20"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // Classroom service unavailable -> 503
        when(classroomServiceClient.getClassroom(500L))
                .thenThrow(new ExternalServiceUnavailableException("classroom-service unreachable"));
        mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Quiz 2",
                                  "type": "QUIZ",
                                  "classroomId": 500,
                                  "subjectId": 2,
                                  "academicPeriodId": 3,
                                  "maxScore": 5.00,
                                  "dueDate": "2026-03-20"
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void shouldExposeActivityEndpointsInOpenApiDocs() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/activities")))
                .andExpect(content().string(containsString("/activities/classroom/{classroomId}")))
                .andExpect(content().string(containsString("/activities/assignment/{teachingAssignmentId}")));
    }
}
