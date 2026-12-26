package br.com.telico.classroom_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import br.com.telico.classroom_service.client.StudentServiceClient;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class EnrollmentConcurrencyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private TeachingAssignmentRepository teachingAssignmentRepository;

    @Autowired
    private ClassroomRepository classroomRepository;

    @Autowired
    private AcademicPeriodRepository academicPeriodRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    private Classroom classroomA;
    private Classroom classroomB;
    private AcademicPeriod period;

    @BeforeEach
    void setUp() {
        enrollmentRepository.deleteAll();
        teachingAssignmentRepository.deleteAll();
        classroomRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        doNothing().when(studentServiceClient).verifyStudentExists(anyLong());

        classroomA = classroomRepository.save(new Classroom(null, "A", "8th Grade", 2026, "Morning", 1));
        classroomB = classroomRepository.save(new Classroom(null, "B", "8th Grade", 2026, "Afternoon", 30));
        period = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-CONC", "Concurrency Period 2026", 2026, AcademicPeriodType.ANNUAL,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 12, 15), AcademicPeriodStatus.ACTIVE, "SCH-01"
        ));
    }

    @Test
    void shouldAllowOnlyOneActiveEnrollmentPerStudentPeriodUnderConcurrentRequests() throws Exception {
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final Long targetClassroom = (i % 2 == 0) ? classroomA.getId() : classroomB.getId();
            Callable<Integer> task = () -> {
                startGate.await();
                MvcResult res = mockMvc.perform(post("/enrollments")
                                .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "studentId": 777,
                                          "classroomId": %d,
                                          "academicPeriodId": %d
                                        }
                                        """.formatted(targetClassroom, period.getId())))
                        .andReturn();
                return res.getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        startGate.countDown();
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

        assertEquals(1, created, "Exactly one concurrent enrollment must succeed");
        assertEquals(threads - 1, conflicts, "All remaining concurrent enrollments must return 409 Conflict");
        assertEquals(1, enrollmentRepository.findFiltered(777L, null, period.getId(), EnrollmentStatus.ACTIVE).size());
    }

    @Test
    void shouldNeverExceedClassroomCapacityUnderConcurrentRequests() throws Exception {
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final long studentId = 900L + i;
            Callable<Integer> task = () -> {
                startGate.await();
                MvcResult res = mockMvc.perform(post("/enrollments")
                                .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "studentId": %d,
                                          "classroomId": %d,
                                          "academicPeriodId": %d
                                        }
                                        """.formatted(studentId, classroomA.getId(), period.getId())))
                        .andReturn();
                return res.getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        startGate.countDown();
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

        assertEquals(1, created, "Classroom with capacity 1 must accept strictly 1 student");
        assertEquals(threads - 1, conflicts, "Overflowing concurrent enrollments must return 409 Conflict");
        assertEquals(1L, enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(
                classroomA.getId(), period.getId(), EnrollmentStatus.ACTIVE));
    }

    @Test
    void shouldAllowReEnrollmentAfterCancellationAndReturn409WhenDeletingReferencedClassroom() throws Exception {
        MvcResult first = mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 555,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomB.getId(), period.getId())))
                .andExpect(status().isCreated())
                .andReturn();

        Long firstId = objectMapper.readTree(first.getResponse().getContentAsString()).get("id").asLong();

        // Deleting a referenced classroom must return 409 Conflict instead of 500
        mockMvc.perform(delete("/classrooms/{id}", classroomB.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Cancel first enrollment -> releases active key
        mockMvc.perform(patch("/enrollments/{id}/status", firstId)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CANCELLED", "reason": "Schedule adjustment" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Re-enrolling same student in same period must now succeed preserving history
        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 555,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomB.getId(), period.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        assertEquals(2, enrollmentRepository.findFiltered(555L, null, period.getId(), null).size());
    }

    @Test
    void shouldRejectNonPositiveClassroomCapacity() throws Exception {
        mockMvc.perform(post("/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "C",
                                  "grade": "8th Grade",
                                  "schoolYear": 2026,
                                  "shift": "Morning",
                                  "capacity": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.capacity").exists());
    }
}
