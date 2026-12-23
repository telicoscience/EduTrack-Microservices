package br.com.telico.classroom_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeacherRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class TeacherAndAssignmentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private TeachingAssignmentRepository assignmentRepository;

    @Autowired
    private TeacherRepository teacherRepository;

    @Autowired
    private ClassroomRepository classroomRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private AcademicPeriodRepository academicPeriodRepository;

    private Classroom classroom;
    private Subject math;
    private Subject physics;
    private AcademicPeriod period;

    @BeforeEach
    void setUp() {
        enrollmentRepository.deleteAll();
        assignmentRepository.deleteAll();
        teacherRepository.deleteAll();
        classroomRepository.deleteAll();
        subjectRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        Classroom c = new Classroom(null, "A", "9th Grade", 2026, "Morning", 30);
        c.setSchoolCode("SCH-01");
        classroom = classroomRepository.save(c);
        math = subjectRepository.save(new Subject(null, "MAT-9", "Mathematics", null, 80, true));
        physics = subjectRepository.save(new Subject(null, "PHY-9", "Physics", null, 60, true));
        period = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-S1", "1st Semester 2026", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "SCH-01"
        ));
    }

    @Test
    void shouldAssignTeacherToMultipleSubjectsInSameClassroomAndPreventDuplicates() throws Exception {
        MvcResult teacherResult = mockMvc.perform(post("/teachers")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "employeeCode": "t-100",
                                  "name": "Prof. Carlos",
                                  "email": "carlos@school.example",
                                  "specialization": "STEM"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeCode").value("T-100"))
                .andReturn();

        Long teacherId = objectMapper.readTree(teacherResult.getResponse().getContentAsString()).get("id").asLong();

        String mathAssignment = """
                {
                  "teacherId": %d,
                  "classroomId": %d,
                  "subjectId": %d,
                  "academicPeriodId": %d,
                  "weeklyHours": 5
                }
                """.formatted(teacherId, classroom.getId(), math.getId(), period.getId());

        MvcResult createdAssignment = mockMvc.perform(post("/teaching-assignments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mathAssignment))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.teacherName").value("Prof. Carlos"))
                .andExpect(jsonPath("$.classroomName").value("A"))
                .andExpect(jsonPath("$.schoolCode").value("SCH-01"))
                .andExpect(jsonPath("$.subjectCode").value("MAT-9"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();

        Long assignmentId = objectMapper.readTree(createdAssignment.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate active assignment must fail with 409
        mockMvc.perform(post("/teaching-assignments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mathAssignment))
                .andExpect(status().isConflict());

        // Same teacher teaching a different subject in the same classroom must succeed (IHC S16 requirement)
        String physicsAssignment = """
                {
                  "teacherId": %d,
                  "classroomId": %d,
                  "subjectId": %d,
                  "academicPeriodId": %d,
                  "weeklyHours": 3
                }
                """.formatted(teacherId, classroom.getId(), physics.getId(), period.getId());

        mockMvc.perform(post("/teaching-assignments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(physicsAssignment))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subjectCode").value("PHY-9"));

        // Query by teacher returns 2 active assignments
        mockMvc.perform(get("/teaching-assignments?teacherId={id}&status=ACTIVE", teacherId)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Deactivate first assignment and verify history preserved
        mockMvc.perform(patch("/teaching-assignments/{id}/deactivate", assignmentId)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(get("/teaching-assignments?teacherId={id}&status=ACTIVE", teacherId)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Re-creating assignment after deactivation succeeds (active key released)
        mockMvc.perform(post("/teaching-assignments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mathAssignment))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void shouldPreventConcurrentDuplicateAssignmentsAndProtectPeriodDateBounds() throws Exception {
        MvcResult teacherResult = mockMvc.perform(post("/teachers")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "employeeCode": "t-200",
                                  "name": "Prof. Clara",
                                  "email": "clara@school.example"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long teacherId = objectMapper.readTree(teacherResult.getResponse().getContentAsString()).get("id").asLong();

        String payload = """
                {
                  "teacherId": %d,
                  "classroomId": %d,
                  "subjectId": %d,
                  "academicPeriodId": %d,
                  "weeklyHours": 4
                }
                """.formatted(teacherId, classroom.getId(), math.getId(), period.getId());

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Integer> task = () -> {
                gate.await();
                return mockMvc.perform(post("/teaching-assignments")
                                .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn().getResponse().getStatus();
            };
            results.add(pool.submit(task));
        }
        gate.countDown();
        int created = 0;
        int conflicts = 0;
        for (Future<Integer> f : results) {
            int code = f.get();
            if (code == 201) {
                created++;
            } else if (code == 409) {
                conflicts++;
            }
        }
        pool.shutdown();

        assertEquals(1, created);
        assertEquals(threads - 1, conflicts);

        // Shrinking period dates so active assignment falls outside must be rejected with 400
        mockMvc.perform(put("/academic-periods/{id}", period.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "2026-S1",
                                  "name": "1st Semester 2026",
                                  "schoolYear": 2026,
                                  "periodType": "SEMESTER",
                                  "startDate": "2026-03-01",
                                  "endDate": "2026-06-30",
                                  "schoolCode": "SCH-01"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Business rule violation"));

        // Non-positive IDs must fail validation with 400
        mockMvc.perform(post("/teaching-assignments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "teacherId": 0,
                                  "classroomId": -1,
                                  "subjectId": 0,
                                  "academicPeriodId": -5
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.teacherId").exists())
                .andExpect(jsonPath("$.fields.classroomId").exists());
    }
}
