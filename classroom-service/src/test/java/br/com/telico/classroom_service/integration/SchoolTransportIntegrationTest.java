package br.com.telico.classroom_service.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SchoolTransportIntegrationTest {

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

    private TeachingAssignment assignment;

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

        Classroom c = new Classroom(null, "7A", "7th Grade", 2026, "Morning", 30);
        c.setSchoolCode("EM-RURAL-01");
        c = classroomRepository.save(c);
        Subject s = subjectRepository.save(new Subject(null, "GEO-7", "Geography", null, 60, true));
        AcademicPeriod p = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-S1", "1st Sem", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "EM-RURAL-01"));
        Teacher t = new Teacher();
        t.setEmployeeCode("T-TR-1");
        t.setName("Prof. Rural");
        t.setEmail("rural@edutrack.local");
        t.setActive(true);
        t = teacherRepository.save(t);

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
        assignment = assignmentRepository.save(ta);

        for (long sid : new long[]{801L, 802L, 803L, 804L}) {
            Enrollment e = new Enrollment(null, sid, c, p, LocalDate.of(2026, 2, 2), EnrollmentStatus.ACTIVE, Instant.now(), null);
            e.setActiveStudentPeriodKey(Enrollment.buildActiveKey(sid, p.getId()));
            enrollmentRepository.save(e);
        }
    }

    @Test
    void flagsAllDiscrepanciesWithZeroNonTransportFalsePositivesAndEnforcesStaffRbac() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        String student = TestJwtFactory.bearer("301", "s@edutrack.local", "Student", "STUDENT", 801L);

        // Student forbidden from transport reconciliation (403)
        mockMvc.perform(get("/attendance/transport/reconcile")
                        .param("assignmentId", String.valueOf(assignment.getId()))
                        .param("date", "2026-04-15")
                        .header(HttpHeaders.AUTHORIZATION, student))
                .andExpect(status().isForbidden());

        // Enroll 801, 802, 803 on school bus routes (804 is NON-transport)
        for (long sid : new long[]{801L, 802L, 803L}) {
            mockMvc.perform(post("/attendance/transport/roster")
                            .header(HttpHeaders.AUTHORIZATION, manager)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    { "studentId": %d, "schoolCode": "EM-RURAL-01", "routeCode": "ROTA-05" }
                                    """.formatted(sid)))
                    .andExpect(status().isCreated());
        }

        // 801 BOARDED (idempotent double send), 803 ROUTE_FAILURE, 802 no boarding
        String boarding801 = """
                { "idempotencyKey": "evt-801-20260415", "studentId": 801, "schoolCode": "EM-RURAL-01", "routeCode": "ROTA-05", "serviceDate": "2026-04-15", "eventStatus": "BOARDED" }
                """;
        mockMvc.perform(post("/attendance/transport/boardings").header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON).content(boarding801))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/attendance/transport/boardings").header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON).content(boarding801))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/attendance/transport/boardings").header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "idempotencyKey": "evt-803-20260415", "studentId": 803, "schoolCode": "EM-RURAL-01", "routeCode": "ROTA-05", "serviceDate": "2026-04-15", "eventStatus": "ROUTE_FAILURE" }
                                """))
                .andExpect(status().isCreated());

        // Daily attendance: 801 ABSENT (safety alert!), 802 PRESENT (no boarding!), 803 ABSENT (route failure!), 804 ABSENT (non-transport -> skipped!)
        mockMvc.perform(put("/attendance/assignments/" + assignment.getId() + "/daily")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "attendanceDate": "2026-04-15",
                                  "teachingPeriods": 2,
                                  "entries": [
                                    { "studentId": 801, "status": "ABSENT" },
                                    { "studentId": 802, "status": "PRESENT" },
                                    { "studentId": 803, "status": "ABSENT" },
                                    { "studentId": 804, "status": "ABSENT" }
                                  ]
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/attendance/transport/reconcile")
                        .param("assignmentId", String.valueOf(assignment.getId()))
                        .param("date", "2026-04-15")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transportEnrolledStudentsChecked").value(3))
                .andExpect(jsonPath("$.nonTransportStudentsSkipped").value(1))
                .andExpect(jsonPath("$.boardedWithoutAttendanceCount").value(1))
                .andExpect(jsonPath("$.attendedWithoutBoardingCount").value(1))
                .andExpect(jsonPath("$.transportFailureAbsenceCount").value(1));

        mockMvc.perform(get("/attendance/transport/dashboard")
                        .param("date", "2026-04-15")
                        .param("schoolCode", "EM-RURAL-01")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTransportFailureEvents").value(1))
                .andExpect(jsonPath("$.routes[0].routeCode").value("ROTA-05"));
    }
}
