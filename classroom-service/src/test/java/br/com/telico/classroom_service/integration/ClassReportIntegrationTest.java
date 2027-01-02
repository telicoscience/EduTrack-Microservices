package br.com.telico.classroom_service.integration;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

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
import br.com.telico.classroom_service.repository.ClassDiaryClosureRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.LessonJournalRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeacherRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.repository.TeachingPlanRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClassReportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClassDiaryClosureRepository closureRepository;

    @Autowired
    private TeachingPlanRepository planRepository;

    @Autowired
    private LessonJournalRepository journalRepository;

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

    private Teacher assignedTeacher;
    private Teacher otherTeacher;
    private TeachingAssignment assignment;

    @BeforeEach
    void setUp() {
        closureRepository.deleteAll();
        planRepository.deleteAll();
        journalRepository.deleteAll();
        attendanceSessionRepository.deleteAll();
        calendarEventRepository.deleteAll();
        enrollmentRepository.deleteAll();
        assignmentRepository.deleteAll();
        teacherRepository.deleteAll();
        classroomRepository.deleteAll();
        subjectRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        Classroom c1 = new Classroom(null, "A", "8th Grade", 2026, "Morning", 30);
        c1.setSchoolCode("NORTH");
        c1 = classroomRepository.save(c1);

        Subject subj = subjectRepository.save(new Subject(null, "MAT-8", "Mathematics", null, 80, true));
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
        ta.setClassroom(c1);
        ta.setSubject(subj);
        ta.setAcademicPeriod(period);
        ta.setWeeklyHours(4);
        ta.setStartDate(period.getStartDate());
        ta.setEndDate(period.getEndDate());
        ta.setStatus(TeachingAssignmentStatus.ACTIVE);
        ta.setActiveAssignmentKey(TeachingAssignment.buildActiveKey(assignedTeacher.getId(), c1.getId(), subj.getId(), period.getId()));
        assignment = assignmentRepository.save(ta);

        Enrollment e = new Enrollment(null, 501L, c1, period, LocalDate.of(2026, 2, 2), EnrollmentStatus.ACTIVE, Instant.now(), null);
        e.setActiveStudentPeriodKey(Enrollment.buildActiveKey(501L, period.getId()));
        enrollmentRepository.save(e);
    }

    @AfterEach
    void tearDown() {
        journalRepository.deleteAll();
        attendanceSessionRepository.deleteAll();
    }

    @Test
    void previewsAndExportsAccessibleCsvAndHtmlReportsWithRbacAndFormulaEscaping() throws Exception {
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", assignedTeacher.getId());
        String otherToken = TestJwtFactory.bearer("202", "carlos@edutrack.local", "Prof. Carlos", "TEACHER", otherTeacher.getId());

        // Seed 1 attendance day + 1 RECORDED lesson (including formula-like prefix to verify CSV neutralization)
        mockMvc.perform(post("/attendance/assignments/" + assignment.getId() + "/daily/bulk")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "attendanceDate": "2026-04-10", "teachingPeriods": 2, "defaultStatus": "PRESENT" }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/lesson-journals/assignments/" + assignment.getId())
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lessonDate": "2026-04-10",
                                  "teachingPeriods": 2,
                                  "topic": "=Linear Equations <script>",
                                  "contentSummary": "Worked examples",
                                  "bnccCodes": "EF08MA07",
                                  "status": "RECORDED"
                                }
                                """))
                .andExpect(status().isCreated());

        // 1. JSON preview contains structured counts and LGPD notice
        mockMvc.perform(get("/reports/assignments/" + assignment.getId() + "/diary")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAttendanceSessions").value(1))
                .andExpect(jsonPath("$.totalRecordedLessons").value(1))
                .andExpect(jsonPath("$.privacyNotice", containsString("LGPD minimized")));

        // 2. CSV export neutralizes formula injection ('=Linear Equations) and sets attachment header
        mockMvc.perform(get("/reports/assignments/" + assignment.getId() + "/diary/export")
                        .param("format", "csv")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".csv")))
                .andExpect(content().string(containsString("'=Linear Equations")));

        // 3. Accessible HTML export has semantic caption/scope and escapes HTML tags
        mockMvc.perform(get("/reports/assignments/" + assignment.getId() + "/diary/export")
                        .param("format", "html")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(".html")))
                .andExpect(content().string(containsString("<caption>Student attendance summary")))
                .andExpect(content().string(containsString("&lt;script&gt;")));

        // 3b. Accessible versioned PDF export returns %PDF-1.4 with metadata, branding, pagination & disclaimer
        mockMvc.perform(get("/reports/assignments/" + assignment.getId() + "/diary/export")
                        .param("format", "pdf")
                        .param("schoolName", "Colegio Norte")
                        .param("lang", "pt-BR")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("application/pdf")))
                .andExpect(header().string("Content-Disposition", containsString(".pdf")))
                .andExpect(content().string(containsString("%PDF-1.4")))
                .andExpect(content().string(containsString("/Lang (pt-BR)")))
                .andExpect(content().string(containsString("/Title (Class Attendance")))
                .andExpect(content().string(containsString("Colegio Norte")))
                .andExpect(content().string(containsString("EduTrack Template v1.0 | Page 1 of 1")))
                .andExpect(content().string(containsString("not an officially signed legal academic transcript")));

        // 4. Unassigned teacher receives 403 Forbidden
        mockMvc.perform(get("/reports/assignments/" + assignment.getId() + "/diary")
                        .header(HttpHeaders.AUTHORIZATION, otherToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void returnsReadOnlySupervisionOverviewForManagerOnlyWithZeroAttendanceWrites() throws Exception {
        String managerToken = TestJwtFactory.managerBearer();
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", assignedTeacher.getId());

        long sessionsBefore = attendanceSessionRepository.count();

        mockMvc.perform(get("/reports/supervision/overview")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/reports/supervision/overview")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readOnly").value(true))
                .andExpect(jsonPath("$.totalAssignments").value(1))
                .andExpect(jsonPath("$.items[0].assignmentId").value(assignment.getId()))
                .andExpect(jsonPath("$.items[0].recordedPeriods").value(0));

        org.junit.jupiter.api.Assertions.assertEquals(sessionsBefore, attendanceSessionRepository.count());
    }
}
