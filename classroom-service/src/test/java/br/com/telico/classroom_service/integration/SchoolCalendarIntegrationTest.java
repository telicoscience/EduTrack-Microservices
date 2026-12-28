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

import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SchoolCalendarIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SchoolCalendarEventRepository calendarEventRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private TeachingAssignmentRepository assignmentRepository;

    @Autowired
    private ClassroomRepository classroomRepository;

    @Autowired
    private AcademicPeriodRepository academicPeriodRepository;

    private AcademicPeriod period;
    private Classroom northA;
    private Classroom northB;
    private Classroom southA;

    @BeforeEach
    void setUp() {
        calendarEventRepository.deleteAll();
        enrollmentRepository.deleteAll();
        assignmentRepository.deleteAll();
        classroomRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        period = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-S1", "1st Semester", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), AcademicPeriodStatus.ACTIVE, null
        ));

        Classroom c1 = new Classroom(null, "A", "8th Grade", 2026, "Morning", 30);
        c1.setSchoolCode("NORTH");
        northA = classroomRepository.save(c1);

        Classroom c2 = new Classroom(null, "B", "8th Grade", 2026, "Afternoon", 30);
        c2.setSchoolCode("NORTH");
        northB = classroomRepository.save(c2);

        Classroom c3 = new Classroom(null, "A", "8th Grade", 2026, "Morning", 30);
        c3.setSchoolCode("SOUTH");
        southA = classroomRepository.save(c3);
    }

    @AfterEach
    void tearDown() {
        calendarEventRepository.deleteAll();
    }

    @Test
    void previewsAndAppliesBatchMakeUpSaturdayAcrossMultipleClassesWithSchoolInheritanceAndCancel() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        String teacher = TestJwtFactory.bearer("201", "teacher@edutrack.local", "Prof. Ana", "TEACHER", 1L);

        // 1. Create a school-wide holiday for SOUTH only on Saturday 2026-04-18
        mockMvc.perform(post("/calendar-events")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "academicPeriodId": %d,
                                  "schoolCode": "SOUTH",
                                  "eventDate": "2026-04-18",
                                  "eventType": "HOLIDAY",
                                  "title": "South City Anniversary",
                                  "teachingPeriods": 0
                                }
                                """.formatted(period.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scope").value("SCHOOL_WIDE"))
                .andExpect(jsonPath("$.countsAsAttendance").value(false));

        // 2. Preview batch make-up Saturday across NORTH A, NORTH B and SOUTH A -> SOUTH A shows holiday conflict
        mockMvc.perform(post("/calendar-events/batch-makeup/preview")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "academicPeriodId": %d,
                                  "eventDate": "2026-04-18",
                                  "eventType": "MAKE_UP_SATURDAY",
                                  "title": "Make-Up Saturday #1",
                                  "teachingPeriods": 4,
                                  "classroomIds": [%d, %d, %d],
                                  "skipConflicts": false
                                }
                                """.formatted(period.getId(), northA.getId(), northB.getId(), southA.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleTargets.length()").value(2))
                .andExpect(jsonPath("$.conflicts.length()").value(1))
                .andExpect(jsonPath("$.canApply").value(false));

        // 3. Apply batch make-up for NORTH A and NORTH B -> creates 2 valid events atomically
        mockMvc.perform(post("/calendar-events/batch-makeup")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "academicPeriodId": %d,
                                  "eventDate": "2026-04-18",
                                  "eventType": "MAKE_UP_SATURDAY",
                                  "title": "Make-Up Saturday #1",
                                  "teachingPeriods": 4,
                                  "classroomIds": [%d, %d],
                                  "skipConflicts": false
                                }
                                """.formatted(period.getId(), northA.getId(), northB.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.skippedCount").value(0))
                .andExpect(jsonPath("$.countsAsAttendance").value(false))
                .andExpect(jsonPath("$.countsAsLessonJournal").value(false));

        // 4. Duplicate batch submission returns 409 Conflict with zero partial writes
        mockMvc.perform(post("/calendar-events/batch-makeup")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "academicPeriodId": %d,
                                  "eventDate": "2026-04-18",
                                  "eventType": "MAKE_UP_SATURDAY",
                                  "title": "Make-Up Saturday #1",
                                  "teachingPeriods": 4,
                                  "classroomIds": [%d, %d],
                                  "skipConflicts": false
                                }
                                """.formatted(period.getId(), northA.getId(), northB.getId())))
                .andExpect(status().isConflict());

        // 5. Teacher reads classroom calendar: SOUTH A sees its school-wide holiday, NORTH A sees its Saturday make-up
        mockMvc.perform(get("/calendar-events")
                        .param("classroomId", String.valueOf(southA.getId()))
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("South City Anniversary"));

        mockMvc.perform(get("/calendar-events")
                        .param("classroomId", String.valueOf(northA.getId()))
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventType").value("MAKE_UP_SATURDAY"))
                .andExpect(jsonPath("$[0].teachingPeriods").value(4));

        // 6. Soft-cancel one event -> hidden from default list, preserved when includeInactive=true
        Long northAEventId = calendarEventRepository.findAllByOrderByEventDateAscIdAsc().stream()
                .filter(e -> e.getClassroom() != null && e.getClassroom().getId().equals(northA.getId()))
                .findFirst().orElseThrow().getId();

        mockMvc.perform(delete("/calendar-events/" + northAEventId)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/calendar-events")
                        .param("classroomId", String.valueOf(northA.getId()))
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/calendar-events")
                        .param("classroomId", String.valueOf(northA.getId()))
                        .param("includeInactive", "true")
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].active").value(false));
    }

    @Test
    void enforcesRbacForCalendarReadAndManagerOnlyWrites() throws Exception {
        String teacher = TestJwtFactory.bearer("201", "teacher@edutrack.local", "Prof. Ana", "TEACHER", 1L);
        String student = TestJwtFactory.bearer("301", "student@edutrack.local", "Lucas", "STUDENT", 101L);

        mockMvc.perform(get("/calendar-events"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/calendar-events").header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isOk());

        mockMvc.perform(get("/calendar-events").header(HttpHeaders.AUTHORIZATION, student))
                .andExpect(status().isOk());

        mockMvc.perform(post("/calendar-events")
                        .header(HttpHeaders.AUTHORIZATION, teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "academicPeriodId": %d,
                                  "eventDate": "2026-04-18",
                                  "eventType": "MAKE_UP_SATURDAY",
                                  "title": "Unauthorized",
                                  "teachingPeriods": 4
                                }
                                """.formatted(period.getId())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/calendar-events/batch-makeup")
                        .header(HttpHeaders.AUTHORIZATION, teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "academicPeriodId": %d,
                                  "eventDate": "2026-04-18",
                                  "eventType": "MAKE_UP_SATURDAY",
                                  "title": "Unauthorized Batch",
                                  "teachingPeriods": 4,
                                  "classroomIds": [%d]
                                }
                                """.formatted(period.getId(), northA.getId())))
                .andExpect(status().isForbidden());
    }

    @Test
    void recordsWeekdayMakeUpWithReferenceWeekdayAndReplacesDateAndBlocksDuplicate() throws Exception {
        String manager = TestJwtFactory.managerBearer();

        // Tuesday 2026-04-21 operating with MONDAY schedule replacing 2026-04-20 (2 periods)
        mockMvc.perform(post("/calendar-events")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "academicPeriodId": %d,
                                  "classroomId": %d,
                                  "eventDate": "2026-04-21",
                                  "eventType": "INSTRUCTIONAL_DAY",
                                  "title": "Terça com horário de segunda",
                                  "teachingPeriods": 2,
                                  "referenceWeekday": "MONDAY",
                                  "replacesDate": "2026-04-20"
                                }
                                """.formatted(period.getId(), northA.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.referenceWeekday").value("MONDAY"))
                .andExpect(jsonPath("$.replacesDate").value("2026-04-20"))
                .andExpect(jsonPath("$.teachingPeriods").value(2));

        // Second make-up replacing the same date on another day is rejected as 409 Conflict
        mockMvc.perform(post("/calendar-events")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "academicPeriodId": %d,
                                  "classroomId": %d,
                                  "eventDate": "2026-04-28",
                                  "eventType": "INSTRUCTIONAL_DAY",
                                  "title": "Reposição duplicada",
                                  "teachingPeriods": 2,
                                  "referenceWeekday": "MONDAY",
                                  "replacesDate": "2026-04-20"
                                }
                                """.formatted(period.getId(), northA.getId())))
                .andExpect(status().isConflict());
    }
}
