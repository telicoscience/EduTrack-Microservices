package br.com.telico.classroom_service.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class DiaryClosureIntegrationTest {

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

    private Teacher teacher;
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

        Teacher t = new Teacher();
        t.setEmployeeCode("T-10");
        t.setName("Prof. Helena");
        t.setEmail("helena@edutrack.local");
        t.setActive(true);
        t.setIdentityUserId("201");
        teacher = teacherRepository.save(t);

        TeachingAssignment ta = new TeachingAssignment();
        ta.setTeacher(teacher);
        ta.setClassroom(c1);
        ta.setSubject(subj);
        ta.setAcademicPeriod(period);
        ta.setWeeklyHours(4);
        ta.setStartDate(period.getStartDate());
        ta.setEndDate(period.getEndDate());
        ta.setStatus(TeachingAssignmentStatus.ACTIVE);
        ta.setActiveAssignmentKey(TeachingAssignment.buildActiveKey(teacher.getId(), c1.getId(), subj.getId(), period.getId()));
        assignment = assignmentRepository.save(ta);

        Enrollment e = new Enrollment(null, 501L, c1, period, LocalDate.of(2026, 2, 2), EnrollmentStatus.ACTIVE, Instant.now(), null);
        e.setActiveStudentPeriodKey(Enrollment.buildActiveKey(501L, period.getId()));
        enrollmentRepository.save(e);
    }

    @AfterEach
    void tearDown() {
        closureRepository.deleteAll();
        journalRepository.deleteAll();
        attendanceSessionRepository.deleteAll();
    }

    @Test
    void enforcesBlockersSubmitCloseWriteLockAndManagerReopenWithAuditReason() throws Exception {
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", teacher.getId());
        String managerToken = TestJwtFactory.managerBearer();

        // 1. Initially has 2 blockers (no attendance + no recorded lessons) -> submit rejected with 400
        mockMvc.perform(get("/diary-closures/assignments/" + assignment.getId())
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.readyToSubmit").value(false))
                .andExpect(jsonPath("$.blockerCount").value(2));

        mockMvc.perform(post("/diary-closures/assignments/" + assignment.getId() + "/submit")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isBadRequest());

        // 2. Resolve both blockers: record 1 attendance session + 1 RECORDED lesson journal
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
                                  "topic": "Linear Equations",
                                  "contentSummary": "Taught class.",
                                  "status": "RECORDED"
                                }
                                """))
                .andExpect(status().isCreated());

        // 3. Now readyToSubmit=true -> teacher submits, cannot finalize close (403)
        mockMvc.perform(post("/diary-closures/assignments/" + assignment.getId() + "/submit")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "notes": "All records verified for term 1" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.submittedByEmail").value("helena@edutrack.local"));

        mockMvc.perform(post("/diary-closures/assignments/" + assignment.getId() + "/close")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isForbidden());

        // 4. Manager closes diary -> writes are locked (400) for attendance & journal!
        mockMvc.perform(post("/diary-closures/assignments/" + assignment.getId() + "/close")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "notes": "Approved by school board" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(post("/attendance/assignments/" + assignment.getId() + "/daily/bulk")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "attendanceDate": "2026-04-11", "teachingPeriods": 2, "defaultStatus": "PRESENT" }
                                """))
                .andExpect(status().isBadRequest());

        // 5. Manager reopens with mandatory reason -> returns to OPEN and unlocks writes
        mockMvc.perform(post("/diary-closures/assignments/" + assignment.getId() + "/reopen")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "notes": "Medical excuse received late for student 501" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.reopenReason").value("Medical excuse received late for student 501"));
    }
}
