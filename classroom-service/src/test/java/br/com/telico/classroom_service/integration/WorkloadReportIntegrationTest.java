package br.com.telico.classroom_service.integration;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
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
class WorkloadReportIntegrationTest {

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

        Classroom c1 = new Classroom(null, "B", "9th Grade", 2026, "Morning", 30);
        c1.setSchoolCode("SOUTH");
        c1 = classroomRepository.save(c1);

        Subject subj = subjectRepository.save(new Subject(null, "HIS-9", "History", null, 60, true));
        AcademicPeriod period = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-B1", "1st Bimester", 2026, AcademicPeriodType.BIMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 4, 30), AcademicPeriodStatus.ACTIVE, "SOUTH"
        ));

        Teacher t = new Teacher();
        t.setEmployeeCode("T-33");
        t.setName("=Prof. <script>Ana");
        t.setEmail("ana@edutrack.local");
        t.setActive(true);
        t.setIdentityUserId("301");
        teacher = teacherRepository.save(t);

        TeachingAssignment ta = new TeachingAssignment();
        ta.setTeacher(teacher);
        ta.setClassroom(c1);
        ta.setSubject(subj);
        ta.setAcademicPeriod(period);
        ta.setWeeklyHours(6);
        ta.setStartDate(period.getStartDate());
        ta.setEndDate(period.getEndDate());
        ta.setStatus(TeachingAssignmentStatus.ACTIVE);
        ta.setActiveAssignmentKey(TeachingAssignment.buildActiveKey(teacher.getId(), c1.getId(), subj.getId(), period.getId()));
        assignmentRepository.save(ta);
    }

    @Test
    void buildsAndExportsTeacherWorkloadAndEndOfTermSummaryForManagerOnly() throws Exception {
        String managerToken = TestJwtFactory.managerBearer();
        String teacherToken = TestJwtFactory.bearer("301", "ana@edutrack.local", "Prof. Ana", "TEACHER", teacher.getId());

        mockMvc.perform(get("/reports/workload")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/reports/workload")
                        .param("schoolCode", "SOUTH")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTeachers").value(1))
                .andExpect(jsonPath("$.totalAssignments").value(1))
                .andExpect(jsonPath("$.totalWeeklyHours").value(6))
                .andExpect(jsonPath("$.openDiariesCount").value(1))
                .andExpect(jsonPath("$.privacyNotice", containsString("LGPD minimized")));

        mockMvc.perform(get("/reports/workload/export")
                        .param("format", "csv")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("edutrack-workload-report.csv")))
                .andExpect(content().string(containsString("'=Prof. <script>Ana")));

        mockMvc.perform(get("/reports/workload/export")
                        .param("format", "html")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<caption>Teacher workload and end-of-term diary closure status</caption>")))
                .andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(not(containsString("<script>"))));
    }
}
