package br.com.telico.classroom_service.integration;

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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(physicsAssignment))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subjectCode").value("PHY-9"));

        // Query by teacher returns 2 active assignments
        mockMvc.perform(get("/teaching-assignments?teacherId={id}&status=ACTIVE", teacherId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Deactivate first assignment and verify history preserved
        mockMvc.perform(patch("/teaching-assignments/{id}/deactivate", assignmentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(get("/teaching-assignments?teacherId={id}&status=ACTIVE", teacherId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }
}
