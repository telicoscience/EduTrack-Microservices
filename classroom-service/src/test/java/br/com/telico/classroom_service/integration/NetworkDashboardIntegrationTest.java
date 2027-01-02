package br.com.telico.classroom_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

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
import br.com.telico.classroom_service.repository.EarlyChildhoodDescriptiveReportRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.LessonJournalRepository;
import br.com.telico.classroom_service.repository.PreEnrollmentRequestRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeacherRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.repository.TeachingPlanRepository;
import br.com.telico.classroom_service.repository.TransportBoardingEventRepository;
import br.com.telico.classroom_service.repository.TransportRosterRepository;
import br.com.telico.classroom_service.service.NetworkDashboardService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NetworkDashboardIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TransportBoardingEventRepository boardingRepository;
    @Autowired private TransportRosterRepository rosterRepository;
    @Autowired private EarlyChildhoodDescriptiveReportRepository descriptiveRepository;
    @Autowired private PreEnrollmentRequestRepository preEnrollmentRepository;
    @Autowired private ClassDiaryClosureRepository closureRepository;
    @Autowired private TeachingPlanRepository planRepository;
    @Autowired private LessonJournalRepository journalRepository;
    @Autowired private AttendanceSessionRepository attendanceSessionRepository;
    @Autowired private SchoolCalendarEventRepository calendarEventRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private TeachingAssignmentRepository assignmentRepository;
    @Autowired private TeacherRepository teacherRepository;
    @Autowired private ClassroomRepository classroomRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private AcademicPeriodRepository academicPeriodRepository;

    private TeachingAssignment northAssign;
    private TeachingAssignment southAssign;

    @BeforeEach
    void setUp() {
        boardingRepository.deleteAll();
        rosterRepository.deleteAll();
        descriptiveRepository.deleteAll();
        preEnrollmentRepository.deleteAll();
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

        Classroom cNorth = new Classroom(null, "8A", "8th Grade", 2026, "Morning", 30);
        cNorth.setSchoolCode("EM-NORTE");
        cNorth = classroomRepository.save(cNorth);

        Classroom cSouth = new Classroom(null, "8B", "8th Grade", 2026, "Morning", 30);
        cSouth.setSchoolCode("EM-SUL");
        cSouth = classroomRepository.save(cSouth);

        Subject sub = subjectRepository.save(new Subject(null, "MAT-8", "Mathematics", null, 80, true));
        AcademicPeriod period = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-S1", "1st Sem", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "EM-NORTE"));

        Teacher t = new Teacher();
        t.setEmployeeCode("T-NET-1");
        t.setName("Prof. Rede");
        t.setEmail("rede@edutrack.local");
        t.setActive(true);
        t = teacherRepository.save(t);

        northAssign = saveAssignment(t, cNorth, sub, period);
        southAssign = saveAssignment(t, cSouth, sub, period);

        saveEnrollment(901L, cNorth, period);
        saveEnrollment(902L, cSouth, period);
    }

    @Test
    void enforcesExact75PercentBoundaryMathMultiSchoolRankingAndAggregateAccountabilityExports() throws Exception {
        // Exact boundary math: 74.99 triggers, 75.00 does NOT trigger
        assertThat(NetworkDashboardService.isBelowStatutoryAttendanceThreshold(new BigDecimal("74.99"))).isTrue();
        assertThat(NetworkDashboardService.isBelowStatutoryAttendanceThreshold(new BigDecimal("75.00"))).isFalse();

        String manager = TestJwtFactory.managerBearer();
        String teacher = TestJwtFactory.bearer("201", "t@edutrack.local", "Teacher", "TEACHER", 1L);

        mockMvc.perform(get("/reports/network/overview").header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isForbidden());

        // Student 901 (EM-NORTE): 4/4 days PRESENT = 100%
        // Student 902 (EM-SUL): 2/4 days PRESENT = 50% (< 75% -> dropout alert!)
        for (int i = 0; i < 4; i++) {
            String date = "2026-04-0" + (i + 1);
            mockMvc.perform(put("/attendance/assignments/" + northAssign.getId() + "/daily")
                            .header(HttpHeaders.AUTHORIZATION, manager)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "attendanceDate": "%s", "teachingPeriods": 2, "entries": [{ "studentId": 901, "status": "PRESENT" }] }
                                    """.formatted(date)))
                    .andExpect(status().isOk());

            String southStatus = i < 2 ? "PRESENT" : "ABSENT";
            mockMvc.perform(put("/attendance/assignments/" + southAssign.getId() + "/daily")
                            .header(HttpHeaders.AUTHORIZATION, manager)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "attendanceDate": "%s", "teachingPeriods": 2, "entries": [{ "studentId": 902, "status": "%s" }] }
                                    """.formatted(date, southStatus)))
                    .andExpect(status().isOk());
        }

        // Network overview ranks EM-NORTE #1 (100%) and EM-SUL #2 (50%, 1 alert)
        mockMvc.perform(get("/reports/network/overview")
                        .param("sortBy", "attendanceRate")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readOnly").value(true))
                .andExpect(jsonPath("$.totalSchools").value(2))
                .andExpect(jsonPath("$.totalBelow75Alerts").value(1))
                .andExpect(jsonPath("$.schools[0].schoolCode").value("EM-NORTE"))
                .andExpect(jsonPath("$.schools[0].rank").value(1))
                .andExpect(jsonPath("$.schools[1].schoolCode").value("EM-SUL"))
                .andExpect(jsonPath("$.schools[1].studentsBelow75Count").value(1));

        // Deterministic <75% alert includes exact attended/total periods and dates
        mockMvc.perform(get("/reports/network/dropout-alerts")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].studentId").value(902))
                .andExpect(jsonPath("$[0].attendedPeriods").value(4))
                .andExpect(jsonPath("$[0].totalRecordedPeriods").value(8))
                .andExpect(jsonPath("$[0].attendancePercentage").value(50.0));

        // Accountability CSV & HTML exports omit individual student IDs (901/902) and CPFs
        mockMvc.perform(get("/reports/network/export")
                        .param("format", "csv")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("edutrack-network-accountability.csv")))
                .andExpect(content().string(containsString("EM-NORTE")))
                .andExpect(content().string(containsString("EM-SUL")))
                .andExpect(content().string(not(containsString("902"))));

        mockMvc.perform(get("/reports/network/export")
                        .param("format", "html")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<caption>Indicadores consolidados por escola</caption>")))
                .andExpect(content().string(not(containsString("902"))));
    }

    private TeachingAssignment saveAssignment(Teacher t, Classroom c, Subject s, AcademicPeriod p) {
        TeachingAssignment ta = new TeachingAssignment();
        ta.setTeacher(t);
        ta.setClassroom(c);
        ta.setSubject(s);
        ta.setAcademicPeriod(p);
        ta.setWeeklyHours(4);
        ta.setStartDate(p.getStartDate());
        ta.setEndDate(p.getEndDate());
        ta.setStatus(TeachingAssignmentStatus.ACTIVE);
        ta.setActiveAssignmentKey(TeachingAssignment.buildActiveKey(t.getId(), c.getId(), s.getId(), p.getId()));
        return assignmentRepository.save(ta);
    }

    private void saveEnrollment(Long studentId, Classroom c, AcademicPeriod p) {
        Enrollment e = new Enrollment(null, studentId, c, p, LocalDate.of(2026, 2, 2), EnrollmentStatus.ACTIVE, Instant.now(), null);
        e.setActiveStudentPeriodKey(Enrollment.buildActiveKey(studentId, p.getId()));
        enrollmentRepository.save(e);
    }
}
