package br.com.telico.classroom_service.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

import com.fasterxml.jackson.databind.JsonNode;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LessonJournalIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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

    private Teacher teacherA;
    private Teacher teacherB;
    private TeachingAssignment taA1;
    private TeachingAssignment taA2;
    private TeachingAssignment taB1;

    @BeforeEach
    void setUp() {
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

        Classroom c2 = new Classroom(null, "B", "8th Grade", 2026, "Afternoon", 30);
        c2.setSchoolCode("NORTH");
        c2 = classroomRepository.save(c2);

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
        teacherA = teacherRepository.save(t1);

        Teacher t2 = new Teacher();
        t2.setEmployeeCode("T-20");
        t2.setName("Prof. Carlos");
        t2.setEmail("carlos@edutrack.local");
        t2.setActive(true);
        t2.setIdentityUserId("202");
        teacherB = teacherRepository.save(t2);

        taA1 = saveAssignment(teacherA, c1, subj, period);
        taA2 = saveAssignment(teacherA, c2, subj, period);
        taB1 = saveAssignment(teacherB, c1, subj, period);
    }

    @AfterEach
    void tearDown() {
        journalRepository.deleteAll();
    }

    @Test
    void supportsLessonJournalLifecycleReviewedCopyAsDraftAndStrictOwnership() throws Exception {
        String tokenA = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", teacherA.getId());
        String studentToken = TestJwtFactory.bearer("301", "ana@edutrack.local", "Ana", "STUDENT", 501L);

        // 1. Teacher A records a lesson in class A1
        String createdJson = mockMvc.perform(post("/lesson-journals/assignments/" + taA1.getId())
                        .header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lessonDate": "2026-04-10",
                                  "teachingPeriods": 2,
                                  "topic": "Linear Equations",
                                  "contentSummary": "Solved 1st-degree equations in pairs.",
                                  "methodology": "Group workshop",
                                  "homework": "Exercises 1-5",
                                  "bnccCodes": "EF08MA07",
                                  "status": "RECORDED"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECORDED"))
                .andExpect(jsonPath("$.bnccCodes").value("EF08MA07"))
                .andReturn().getResponse().getContentAsString();

        JsonNode createdNode = objectMapper.readTree(createdJson);
        long sourceId = createdNode.get("id").asLong();

        // 2. Preview copy into own class A2 on 2026-04-13 -> eligible, defaults to DRAFT
        mockMvc.perform(post("/lesson-journals/" + sourceId + "/copy/preview")
                        .header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targets": [
                                    { "teachingAssignmentId": %d, "lessonDate": "2026-04-13" }
                                  ]
                                }
                                """.formatted(taA2.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetStatus").value("DRAFT"))
                .andExpect(jsonPath("$.canApply").value(true))
                .andExpect(jsonPath("$.eligibleTargets.length()").value(1));

        // 3. Apply copy -> creates DRAFT in A2 with copiedFromEntryId provenance
        String copyJson = mockMvc.perform(post("/lesson-journals/" + sourceId + "/copy")
                        .header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targets": [
                                    { "teachingAssignmentId": %d, "lessonDate": "2026-04-13" }
                                  ]
                                }
                                """.formatted(taA2.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdCount").value(1))
                .andExpect(jsonPath("$.createdEntries[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.createdEntries[0].copiedFromEntryId").value(sourceId))
                .andReturn().getResponse().getContentAsString();

        long copiedId = objectMapper.readTree(copyJson).get("createdEntries").get(0).get("id").asLong();

        // 4. Teacher A reviews copied DRAFT and promotes it to RECORDED via PUT
        mockMvc.perform(put("/lesson-journals/" + copiedId)
                        .header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lessonDate": "2026-04-13",
                                  "teachingPeriods": 2,
                                  "topic": "Linear Equations (Reviewed)",
                                  "contentSummary": "Adapted examples for afternoon class.",
                                  "status": "RECORDED"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECORDED"))
                .andExpect(jsonPath("$.topic").value("Linear Equations (Reviewed)"));

        // 5. Teacher A CANNOT copy into Teacher B's assignment -> 403 Forbidden
        mockMvc.perform(post("/lesson-journals/" + sourceId + "/copy/preview")
                        .header(HttpHeaders.AUTHORIZATION, tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targets": [
                                    { "teachingAssignmentId": %d, "lessonDate": "2026-04-14" }
                                  ]
                                }
                                """.formatted(taB1.getId())))
                .andExpect(status().isForbidden());

        // 6. Student CANNOT access lesson journals -> 403 Forbidden
        mockMvc.perform(get("/lesson-journals/assignments/" + taA1.getId())
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isForbidden());

        // 7. Soft-cancel copied entry -> hidden by default, visible when includeCancelled=true
        mockMvc.perform(delete("/lesson-journals/" + copiedId)
                        .header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/lesson-journals/assignments/" + taA2.getId())
                        .header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/lesson-journals/assignments/" + taA2.getId())
                        .param("includeCancelled", "true")
                        .header(HttpHeaders.AUTHORIZATION, tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"));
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
