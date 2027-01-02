package br.com.telico.classroom_service.integration;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
class EducacensoExportIntegrationTest {

    @Autowired private MockMvc mockMvc;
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

        Classroom c = new Classroom(null, "8A", "8th Grade", 2026, "Morning", 30);
        c.setSchoolCode("EM-INEP-01");
        c = classroomRepository.save(c);

        Subject s = subjectRepository.save(new Subject(null, "MAT-8", "Mathematics", null, 80, true));
        AcademicPeriod p = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-S1", "1st Sem", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, "EM-INEP-01"
        ));

        Teacher t = new Teacher();
        t.setEmployeeCode("T-INEP-01");
        t.setName("Prof. Ana INEP");
        t.setEmail("ana.inep@edutrack.local");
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
        assignmentRepository.save(ta);

        Enrollment e = new Enrollment(null, 901L, c, p, LocalDate.of(2026, 2, 5), EnrollmentStatus.ACTIVE, Instant.now(), null);
        e.setActiveStudentPeriodKey(Enrollment.buildActiveKey(901L, p.getId()));
        enrollmentRepository.save(e);
    }

    @Test
    void validatesAndExportsPipeDelimitedEducacensoRecords00Through60ForManagerOnly() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        String teacher = TestJwtFactory.bearer("201", "t@edutrack.local", "Teacher", "TEACHER", 1L);

        mockMvc.perform(get("/reports/educacenso/validate").param("schoolCode", "EM-INEP-01")
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isForbidden());

        // Missing schoolCode yields actionable validation issue
        mockMvc.perform(get("/reports/educacenso/validate")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.issues[0].code").value("MISSING_SCHOOL_CODE"));

        // Valid school passes all structural checks
        mockMvc.perform(get("/reports/educacenso/validate").param("schoolCode", "EM-INEP-01").param("censusYear", "2026")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.classroomCount").value(1))
                .andExpect(jsonPath("$.enrollmentCount").value(1));

        // Pipe-delimited export contains Registros 00, 10, 20, 30, 40, 50, 60
        mockMvc.perform(get("/reports/educacenso/export").param("schoolCode", "EM-INEP-01").param("censusYear", "2026")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("educacenso-em-inep-01-2026.txt")))
                .andExpect(content().string(containsString("00|EM-INEP-01|2026|2026-v1|")))
                .andExpect(content().string(containsString("10|EM-INEP-01|1|STANDARD")))
                .andExpect(content().string(containsString("20|EM-INEP-01|")))
                .andExpect(content().string(containsString("30|EM-INEP-01|TEACHER|")))
                .andExpect(content().string(containsString("30|EM-INEP-01|STUDENT|901")))
                .andExpect(content().string(containsString("40|EM-INEP-01|")))
                .andExpect(content().string(containsString("50|EM-INEP-01|")))
                .andExpect(content().string(containsString("60|EM-INEP-01|")));
    }
}
