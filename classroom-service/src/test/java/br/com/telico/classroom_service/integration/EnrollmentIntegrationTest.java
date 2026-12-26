package br.com.telico.classroom_service.integration;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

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
import br.com.telico.classroom_service.exception.ExternalServiceUnavailableException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class EnrollmentIntegrationTest {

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
    private AcademicPeriod period2025;
    private AcademicPeriod period2026;

    @BeforeEach
    void setUp() {
        enrollmentRepository.deleteAll();
        teachingAssignmentRepository.deleteAll();
        classroomRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        classroomA = classroomRepository.save(new Classroom(null, "A", "8th Grade", 2026, "Morning", 1));
        classroomB = classroomRepository.save(new Classroom(null, "B", "8th Grade", 2026, "Afternoon", 30));

        period2025 = academicPeriodRepository.save(new AcademicPeriod(
                null, "2025-ANNUAL", "School Year 2025", 2025, AcademicPeriodType.ANNUAL,
                LocalDate.of(2025, 2, 1), LocalDate.of(2025, 12, 15), AcademicPeriodStatus.ACTIVE, "SCH-01"
        ));
        period2026 = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-ANNUAL", "School Year 2026", 2026, AcademicPeriodType.ANNUAL,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 12, 15), AcademicPeriodStatus.ACTIVE, "SCH-01"
        ));
    }

    @Test
    void shouldPreserveHistoryAcrossSchoolYearsAndTransfers() throws Exception {
        doNothing().when(studentServiceClient).verifyStudentExists(101L);

        // Enroll in 2025 and mark COMPLETED
        MvcResult r2025 = mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 101,
                                  "classroomId": %d,
                                  "academicPeriodId": %d,
                                  "enrollmentDate": "2025-02-10"
                                }
                                """.formatted(classroomA.getId(), period2025.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        Long id2025 = objectMapper.readTree(r2025.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(patch("/enrollments/{id}/status", id2025)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "COMPLETED", "reason": "Promoted to next grade" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Enroll in 2026 classroom A
        MvcResult r2026 = mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 101,
                                  "classroomId": %d,
                                  "academicPeriodId": %d,
                                  "enrollmentDate": "2026-02-05"
                                }
                                """.formatted(classroomA.getId(), period2026.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        Long id2026 = objectMapper.readTree(r2026.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate active enrollment in 2026 rejected with 409
        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 101,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomB.getId(), period2026.getId())))
                .andExpect(status().isConflict());

        // Transfer from A to B in 2026 preserves old record as TRANSFERRED and creates new ACTIVE
        mockMvc.perform(post("/enrollments/{id}/transfer", id2026)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetClassroomId": %d,
                                  "transferDate": "2026-03-10",
                                  "reason": "Family requested afternoon shift"
                                }
                                """.formatted(classroomB.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classroomId").value(classroomB.getId()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Full history for student 101 has 3 records (2026 ACTIVE, 2026 TRANSFERRED, 2025 COMPLETED)
        mockMvc.perform(get("/enrollments/student/101/history")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[1].status").value("TRANSFERRED"))
                .andExpect(jsonPath("$[2].status").value("COMPLETED"));
    }

    @Test
    void shouldReturn503WhenStudentServiceUnavailableAnd404WhenStudentMissing() throws Exception {
        doThrow(new ExternalServiceUnavailableException("student-service unreachable"))
                .when(studentServiceClient).verifyStudentExists(500L);

        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 500,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomB.getId(), period2026.getId())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        doThrow(new ResourceNotFoundException("Student", 999L))
                .when(studentServiceClient).verifyStudentExists(999L);

        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 999,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomB.getId(), period2026.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldEnforceClassroomCapacityLimit() throws Exception {
        doNothing().when(studentServiceClient).verifyStudentExists(201L);
        doNothing().when(studentServiceClient).verifyStudentExists(202L);

        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 201,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomA.getId(), period2026.getId())))
                .andExpect(status().isCreated());

        // classroomA capacity is 1, so second active student must fail with 409
        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 202,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomA.getId(), period2026.getId())))
                .andExpect(status().isConflict());
    }
}
