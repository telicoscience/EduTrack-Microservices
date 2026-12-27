package br.com.telico.classroom_service.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.fasterxml.jackson.databind.ObjectMapper;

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
class TeachingPlanAndBnccIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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

    private Subject math;
    private Teacher teacherA;
    private Teacher teacherB;
    private TeachingAssignment taA;
    private TeachingAssignment taB;

    @BeforeEach
    void setUp() {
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

        math = subjectRepository.save(new Subject(null, "MAT-8", "Mathematics", null, 80, true));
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
        teacherA = teacherRepository.save(t1);

        Teacher t2 = new Teacher();
        t2.setEmployeeCode("T-20");
        t2.setName("Prof. Carlos");
        t2.setEmail("carlos@edutrack.local");
        t2.setActive(true);
        t2.setIdentityUserId("202");
        teacherB = teacherRepository.save(t2);

        taA = saveAssignment(teacherA, c1, math, period);
        taB = saveAssignment(teacherB, c1, math, period);
    }

    @AfterEach
    void tearDown() {
        planRepository.deleteAll();
        journalRepository.deleteAll();
    }

    @Test
    void searchesBnccCatalogCreatesReusablePlanAndAppliesStrictlyAsDraft() throws Exception {
        String tokenA = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", teacherA.getId());
        String tokenB = TestJwtFactory.bearer("202", "carlos@edutrack.local", "Prof. Carlos", "TEACHER", teacherB.getId());

        // 1. Seeded BNCC skills catalog is searchable by code/keyword
        mockMvc.perform(get("/bncc-skills")
                        .param("query", "EF08MA07")
                        .header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value("EF08MA07"));

        // 2. Teacher A creates a shared reusable teaching plan tagged with EF08MA07
        String planJson = mockMvc.perform(post("/teaching-plans")
                        .header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "subjectId": %d,
                                  "title": "Cartesian Linear Equations",
                                  "gradeLevel": "8th Grade",
                                  "estimatedPeriods": 2,
                                  "objectives": "Plot linear equations on the Cartesian plane.",
                                  "contentOutline": "Slope-intercept form and pair graphing lab.",
                                  "methodology": "Guided workshop",
                                  "bnccCodes": ["EF08MA07", "EF08MA08"],
                                  "sharedWithSchool": true
                                }
                                """.formatted(math.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bnccSkills.length()").value(2))
                .andExpect(jsonPath("$.sharedWithSchool").value(true))
                .andReturn().getResponse().getContentAsString();

        long planId = objectMapper.readTree(planJson).get("id").asLong();

        // 3. Teacher B can SEE and APPLY the shared plan to Teacher B's own assignment -> creates DRAFT only!
        mockMvc.perform(get("/teaching-plans")
                        .header(HttpHeaders.AUTHORIZATION, tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/teaching-plans/" + planId + "/apply")
                        .header(HttpHeaders.AUTHORIZATION, tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targets": [
                                    { "teachingAssignmentId": %d, "lessonDate": "2026-04-15" }
                                  ]
                                }
                                """.formatted(taB.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createsDraftOnly").value(true))
                .andExpect(jsonPath("$.recordsTaughtLesson").value(false))
                .andExpect(jsonPath("$.createdDraftEntries[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.createdDraftEntries[0].bnccCodes").value("EF08MA07, EF08MA08"));

        // 4. Teacher B CANNOT archive Teacher A's plan -> 403 Forbidden
        mockMvc.perform(delete("/teaching-plans/" + planId)
                        .header(HttpHeaders.AUTHORIZATION, tokenB))
                .andExpect(status().isForbidden());

        // 5. Teacher B CANNOT apply plan to Teacher A's assignment -> 403 Forbidden
        mockMvc.perform(post("/teaching-plans/" + planId + "/apply")
                        .header(HttpHeaders.AUTHORIZATION, tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targets": [
                                    { "teachingAssignmentId": %d, "lessonDate": "2026-04-16" }
                                  ]
                                }
                                """.formatted(taA.getId())))
                .andExpect(status().isForbidden());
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
}
