package br.com.telico.grade_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.repository.BnccDiagnosticOutcomeRepository;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.ReinforcementTrackRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BnccDiagnosticAndReinforcementIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private BnccDiagnosticOutcomeRepository diagnosticRepository;
    @Autowired private ReinforcementTrackRepository trackRepository;
    @Autowired private GradeRepository gradeRepository;
    @MockitoBean private StudentServiceClient studentServiceClient;

    @BeforeEach
    void setUp() {
        diagnosticRepository.deleteAll();
        trackRepository.deleteAll();
        gradeRepository.deleteAll();
    }

    @Test
    void recordsBnccDiagnosticsAggregatesSkillMapAssignsReinforcementAndEnforcesOwnershipRbac() throws Exception {
        String teacher = TestJwtFactory.bearer("201", "t@edutrack.local", "Prof. Helena", "TEACHER", 1L);
        String student10 = TestJwtFactory.bearer("310", "s10@edutrack.local", "Student 10", "STUDENT", 10L);
        when(studentServiceClient.getCurrentStudentId()).thenReturn(10L);

        // Record 2 diagnostic outcomes for EF08MA07 (1 CONSOLIDATED, 1 DEVELOPING)
        mockMvc.perform(post("/analytics/bncc-diagnostics")
                        .header(HttpHeaders.AUTHORIZATION, teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 10, "classroomId": 5, "academicPeriodId": 1, "bnccSkillCode": "EF08MA07", "masteryLevel": "DEVELOPING", "notes": "Needs equation practice" }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/analytics/bncc-diagnostics")
                        .header(HttpHeaders.AUTHORIZATION, teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 11, "classroomId": 5, "academicPeriodId": 1, "bnccSkillCode": "EF08MA07", "masteryLevel": "CONSOLIDATED" }
                                """))
                .andExpect(status().isCreated());

        // Summative grades table remains completely untouched (0 rows)
        assertThat(gradeRepository.count()).isZero();

        // Classroom skill map returns 50.00% consolidation rate
        mockMvc.perform(get("/analytics/bncc-diagnostics/classroom/5/skill-map")
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affectsSummativeGrades").value(false))
                .andExpect(jsonPath("$.skills[0].bnccSkillCode").value("EF08MA07"))
                .andExpect(jsonPath("$.skills[0].consolidationRatePct").value(50.0));

        // Student 10 sees own skill map, gets 403 on Student 11 and classroom skill map
        mockMvc.perform(get("/analytics/bncc-diagnostics/student/10/skill-map")
                        .header(HttpHeaders.AUTHORIZATION, student10))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/analytics/bncc-diagnostics/student/11/skill-map")
                        .header(HttpHeaders.AUTHORIZATION, student10))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/analytics/bncc-diagnostics/classroom/5/skill-map")
                        .header(HttpHeaders.AUTHORIZATION, student10))
                .andExpect(status().isForbidden());

        // Assign & complete reinforcement track for Student 10
        MvcResult trackRes = mockMvc.perform(post("/analytics/reinforcement-tracks")
                        .header(HttpHeaders.AUTHORIZATION, teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 10, "classroomId": 5, "bnccSkillCode": "EF08MA07", "title": "Linear Equations Guided Practice", "instructions": "Complete 5 worked exercises" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andReturn();
        long trackId = objectMapper.readTree(trackRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(patch("/analytics/reinforcement-tracks/" + trackId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/analytics/reinforcement-tracks/student/10")
                        .header(HttpHeaders.AUTHORIZATION, student10))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
    }
}
