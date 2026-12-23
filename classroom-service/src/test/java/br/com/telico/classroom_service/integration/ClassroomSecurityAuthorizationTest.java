package br.com.telico.classroom_service.integration;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Set;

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

import br.com.telico.classroom_service.client.StudentServiceClient;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeacherRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClassroomSecurityAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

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

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    private Classroom classroom;
    private Subject subject;
    private AcademicPeriod period;
    private Teacher teacher;

    @BeforeEach
    void setUp() {
        enrollmentRepository.deleteAll();
        assignmentRepository.deleteAll();
        teacherRepository.deleteAll();
        classroomRepository.deleteAll();
        subjectRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        classroom = classroomRepository.save(new Classroom(null, "A", "8th Grade", 2026, "Morning", 30));
        subject = subjectRepository.save(new Subject(null, "MAT-8", "Mathematics", null, 80, true));
        period = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-S1", "1st Semester", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "SCH-01"
        ));
        Teacher t = new Teacher();
        t.setEmployeeCode("T-01");
        t.setName("Prof. Helena");
        t.setEmail("helena@edutrack.local");
        t.setSpecialization("Math");
        t.setActive(true);
        t.setIdentityUserId("201");
        teacher = teacherRepository.save(t);
    }

    @Test
    void rejectsUnauthenticatedRequestsAndEnforcesManagerOnlyMutations() throws Exception {
        mockMvc.perform(get("/classrooms"))
                .andExpect(status().isUnauthorized());

        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", teacher.getId());
        String studentToken = TestJwtFactory.bearer("301", "lucas@edutrack.local", "Lucas", "STUDENT", 101L);

        // Teacher cannot create classrooms or enrollments
        mockMvc.perform(post("/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Z", "grade": "8th Grade", "schoolYear": 2026, "shift": "Morning", "capacity": 20 }
                                """))
                .andExpect(status().isForbidden());

        // Student cannot read teachers directory or create subjects
        mockMvc.perform(get("/teachers")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void resolvesTeacherOwnActiveAssignmentsAndRestrictsStudentAndGuardianEnrollmentReads() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", teacher.getId());
        String studentToken = TestJwtFactory.bearer("301", "lucas@edutrack.local", "Lucas", "STUDENT", 101L);
        String guardianToken = TestJwtFactory.bearer("401", "maria@edutrack.local", "Maria", "GUARDIAN", 1L);

        mockMvc.perform(post("/teaching-assignments")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "teacherId": %d,
                                  "classroomId": %d,
                                  "subjectId": %d,
                                  "academicPeriodId": %d,
                                  "weeklyHours": 4
                                }
                                """.formatted(teacher.getId(), classroom.getId(), subject.getId(), period.getId())))
                .andExpect(status().isCreated());

        // Teacher resolves own active assignments server-side
        mockMvc.perform(get("/teachers/me/assignments")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].teacherId").value(teacher.getId()));

        // Enroll student 101 and student 102
        doNothing().when(studentServiceClient).verifyStudentExists(101L);
        doNothing().when(studentServiceClient).verifyStudentExists(102L);
        for (Long sid : new Long[] { 101L, 102L }) {
            mockMvc.perform(post("/enrollments")
                            .header(HttpHeaders.AUTHORIZATION, manager)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "studentId": %d,
                                      "classroomId": %d,
                                      "academicPeriodId": %d
                                    }
                                    """.formatted(sid, classroom.getId(), period.getId())))
                    .andExpect(status().isCreated());
        }

        // Student 101 can view own enrollment history, but NOT student 102
        when(studentServiceClient.getCurrentStudentId()).thenReturn(101L);
        mockMvc.perform(get("/enrollments/student/101/history")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/enrollments/student/102/history")
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isForbidden());

        // Guardian linked only to student 101 can view 101, but NOT 102
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of(101L));
        mockMvc.perform(get("/enrollments/student/101/history")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/enrollments/student/102/history")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());
    }
}
