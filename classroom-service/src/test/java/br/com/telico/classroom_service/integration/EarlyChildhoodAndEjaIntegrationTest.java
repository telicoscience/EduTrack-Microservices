package br.com.telico.classroom_service.integration;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.ClassDiaryClosureRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EarlyChildhoodDescriptiveReportRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.LessonJournalRepository;
import br.com.telico.classroom_service.repository.PreEnrollmentRequestRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.repository.TeachingPlanRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EarlyChildhoodAndEjaIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EarlyChildhoodDescriptiveReportRepository descriptiveRepository;
    @Autowired private PreEnrollmentRequestRepository preEnrollmentRepository;
    @Autowired private ClassDiaryClosureRepository closureRepository;
    @Autowired private TeachingPlanRepository planRepository;
    @Autowired private LessonJournalRepository journalRepository;
    @Autowired private AttendanceSessionRepository attendanceSessionRepository;
    @Autowired private SchoolCalendarEventRepository calendarEventRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private TeachingAssignmentRepository assignmentRepository;
    @Autowired private ClassroomRepository classroomRepository;

    @BeforeEach
    void setUp() {
        descriptiveRepository.deleteAll();
        preEnrollmentRepository.deleteAll();
        closureRepository.deleteAll();
        planRepository.deleteAll();
        journalRepository.deleteAll();
        attendanceSessionRepository.deleteAll();
        calendarEventRepository.deleteAll();
        enrollmentRepository.deleteAll();
        assignmentRepository.deleteAll();
        classroomRepository.deleteAll();
    }

    @Test
    void enforcesEarlyChildhoodNonNumericGuardrailBnccDescriptiveReportsAndEjaStages() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        String guardian = TestJwtFactory.bearer("401", "g@edutrack.local", "Guardian", "GUARDIAN", 40L);

        // Create EARLY_CHILDHOOD classroom
        MvcResult ecRes = mockMvc.perform(post("/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Pre-II A",
                                  "grade": "Educacao Infantil",
                                  "schoolYear": 2026,
                                  "shift": "Morning",
                                  "capacity": 20,
                                  "schoolCode": "EM-INF-01",
                                  "educationModality": "EARLY_CHILDHOOD"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.educationModality").value("EARLY_CHILDHOOD"))
                .andReturn();
        long ecClassId = objectMapper.readTree(ecRes.getResponse().getContentAsString()).get("id").asLong();

        // Create EJA classroom with stage/segment
        MvcResult ejaRes = mockMvc.perform(post("/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "EJA Noite A",
                                  "grade": "EJA",
                                  "schoolYear": 2026,
                                  "shift": "Evening",
                                  "capacity": 35,
                                  "schoolCode": "EM-INF-01",
                                  "educationModality": "EJA",
                                  "ejaStageSegment": "1o Segmento - Etapa II"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.educationModality").value("EJA"))
                .andExpect(jsonPath("$.ejaStageSegment").value("1o Segmento - Etapa II"))
                .andReturn();
        long ejaClassId = objectMapper.readTree(ejaRes.getResponse().getContentAsString()).get("id").asLong();

        // EARLY_CHILDHOOD rejects numeric grading (400); EJA permits numeric grading (200)
        mockMvc.perform(get("/reports/descriptive/classrooms/" + ecClassId + "/numeric-grading-check")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/reports/descriptive/classrooms/" + ejaClassId + "/numeric-grading-check")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numericGradingAllowed").value(true));

        // Draft BNCC descriptive report is hidden from guardian until published
        MvcResult draft = mockMvc.perform(post("/reports/descriptive")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 701,
                                  "classroomId": %d,
                                  "academicPeriodId": 1,
                                  "bnccFieldOfExperience": "O_EU_O_OUTRO_E_O_NOS",
                                  "narrativeText": "Demonstra autonomia nas interacoes em grupo.",
                                  "publishNow": false
                                }
                                """.formatted(ecClassId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        long reportId = objectMapper.readTree(draft.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/reports/descriptive/student/701")
                        .header(HttpHeaders.AUTHORIZATION, guardian))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(patch("/reports/descriptive/" + reportId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(get("/reports/descriptive/student/701")
                        .header(HttpHeaders.AUTHORIZATION, guardian))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].bnccFieldOfExperience").value("O_EU_O_OUTRO_E_O_NOS"));
    }
}
