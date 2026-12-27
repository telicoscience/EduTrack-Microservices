package br.com.telico.classroom_service.integration;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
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
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeacherRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AttendanceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AttendanceSessionRepository attendanceSessionRepository;

    @Autowired
    private SchoolCalendarEventRepository calendarEventRepository;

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

    private TeachingAssignment assignment;
    private Teacher assignedTeacher;
    private Teacher otherTeacher;

    @BeforeEach
    void setUp() {
        attendanceSessionRepository.deleteAll();
        calendarEventRepository.deleteAll();
        enrollmentRepository.deleteAll();
        assignmentRepository.deleteAll();
        teacherRepository.deleteAll();
        classroomRepository.deleteAll();
        subjectRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        Classroom classroom = new Classroom(null, "A", "8th Grade", 2026, "Morning", 30);
        classroom.setSchoolCode("NORTH");
        classroom = classroomRepository.save(classroom);

        Subject subject = subjectRepository.save(new Subject(null, "MAT-8", "Mathematics", null, 80, true));
        AcademicPeriod period = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-S1", "1st Semester", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "NORTH"
        ));

        Teacher t1 = new Teacher();
        t1.setEmployeeCode("T-10");
        t1.setName("Prof. Helena");
        t1.setEmail("helena@edutrack.local");
        t1.setActive(true);
        t1.setIdentityUserId("201");
        assignedTeacher = teacherRepository.save(t1);

        Teacher t2 = new Teacher();
        t2.setEmployeeCode("T-20");
        t2.setName("Prof. Carlos");
        t2.setEmail("carlos@edutrack.local");
        t2.setActive(true);
        t2.setIdentityUserId("202");
        otherTeacher = teacherRepository.save(t2);

        TeachingAssignment ta = new TeachingAssignment();
        ta.setTeacher(assignedTeacher);
        ta.setClassroom(classroom);
        ta.setSubject(subject);
        ta.setAcademicPeriod(period);
        ta.setWeeklyHours(4);
        ta.setStartDate(period.getStartDate());
        ta.setEndDate(period.getEndDate());
        ta.setStatus(TeachingAssignmentStatus.ACTIVE);
        ta.setActiveAssignmentKey(TeachingAssignment.buildActiveKey(
                assignedTeacher.getId(), classroom.getId(), subject.getId(), period.getId()));
        assignment = assignmentRepository.save(ta);

        for (Long sid : new Long[] { 501L, 502L }) {
            Enrollment e = new Enrollment(null, sid, classroom, period, LocalDate.of(2026, 2, 2), EnrollmentStatus.ACTIVE, Instant.now(), null);
            e.setActiveStudentPeriodKey(Enrollment.buildActiveKey(sid, period.getId()));
            enrollmentRepository.save(e);
        }
    }

    @AfterEach
    void tearDown() {
        attendanceSessionRepository.deleteAll();
    }

    @Test
    void supportsDailyRollCallBulkDayIsolationTermGridAndOwnershipBoundaries() throws Exception {
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", assignedTeacher.getId());
        String otherTeacherToken = TestJwtFactory.bearer("202", "carlos@edutrack.local", "Prof. Carlos", "TEACHER", otherTeacher.getId());
        String student501Token = TestJwtFactory.bearer("301", "ana@edutrack.local", "Ana", "STUDENT", 501L);
        String guardianToken = TestJwtFactory.bearer("401", "maria@edutrack.local", "Maria", "GUARDIAN", 1L);

        // 1. Bulk mark Day 1 (2026-04-10) all PRESENT (2 teaching periods)
        mockMvc.perform(post("/attendance/assignments/" + assignment.getId() + "/daily/bulk")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "attendanceDate": "2026-04-10",
                                  "teachingPeriods": 2,
                                  "defaultStatus": "PRESENT",
                                  "notes": "Unit 2 introduction"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.presentCount").value(2))
                .andExpect(jsonPath("$.absentCount").value(0));

        // 2. Record Day 2 (2026-04-12) with exception (501 PRESENT, 502 ABSENT) -> Day 1 remains untouched!
        mockMvc.perform(put("/attendance/assignments/" + assignment.getId() + "/daily")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "attendanceDate": "2026-04-12",
                                  "teachingPeriods": 2,
                                  "notes": "Exercises",
                                  "entries": [
                                    { "studentId": 501, "status": "PRESENT" },
                                    { "studentId": 502, "status": "ABSENT", "justification": "Unexcused" }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.presentCount").value(1))
                .andExpect(jsonPath("$.absentCount").value(1));

        // 3. Term grid shows both dates, 4 total periods, 501 = 100%, 502 = 50% (belowThreshold=true)
        mockMvc.perform(get("/attendance/assignments/" + assignment.getId() + "/grid")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecordedSessions").value(2))
                .andExpect(jsonPath("$.totalRecordedPeriods").value(4))
                .andExpect(jsonPath("$.minimumAttendancePercentage").value(75.0))
                .andExpect(jsonPath("$.students[0].studentId").value(501))
                .andExpect(jsonPath("$.students[0].attendancePercentage").value(100.0))
                .andExpect(jsonPath("$.students[0].belowThreshold").value(false))
                .andExpect(jsonPath("$.students[1].studentId").value(502))
                .andExpect(jsonPath("$.students[1].attendancePercentage").value(50.0))
                .andExpect(jsonPath("$.students[1].belowThreshold").value(true));

        // 4. Unassigned teacher gets 403 Forbidden on both read and write
        mockMvc.perform(get("/attendance/assignments/" + assignment.getId() + "/grid")
                        .header(HttpHeaders.AUTHORIZATION, otherTeacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/attendance/assignments/" + assignment.getId() + "/daily/bulk")
                        .header(HttpHeaders.AUTHORIZATION, otherTeacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "attendanceDate": "2026-04-14", "teachingPeriods": 2, "defaultStatus": "PRESENT" }
                                """))
                .andExpect(status().isForbidden());

        // 5. Student 501 can read own attendance summary, NOT 502; Guardian reads only active linked student 502
        when(studentServiceClient.getCurrentStudentId()).thenReturn(501L);
        mockMvc.perform(get("/attendance/students/501/summary")
                        .header(HttpHeaders.AUTHORIZATION, student501Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects.length()").value(1))
                .andExpect(jsonPath("$.subjects[0].attendancePercentage").value(100.0));

        mockMvc.perform(get("/attendance/students/502/summary")
                        .header(HttpHeaders.AUTHORIZATION, student501Token))
                .andExpect(status().isForbidden());

        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of(502L));
        mockMvc.perform(get("/attendance/students/502/summary")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects[0].belowThreshold").value(true));

        mockMvc.perform(get("/attendance/students/501/summary")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());
    }
}
