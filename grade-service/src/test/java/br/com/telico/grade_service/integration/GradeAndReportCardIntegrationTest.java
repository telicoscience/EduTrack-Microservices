package br.com.telico.grade_service.integration;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.grade_service.client.ActivityServiceClient;
import br.com.telico.grade_service.client.ActivityServiceClient.ActivitySummary;
import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.client.StudentServiceClient.StudentSummary;
import br.com.telico.grade_service.exception.ExternalServiceUnavailableException;
import br.com.telico.grade_service.repository.GradeHistoryRepository;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.GradingPolicyRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class GradeAndReportCardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private GradeHistoryRepository historyRepository;

    @Autowired
    private GradeRepository gradeRepository;

    @Autowired
    private GradingPolicyRepository policyRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    @MockitoBean
    private ActivityServiceClient activityServiceClient;

    @BeforeEach
    void setUp() {
        historyRepository.deleteAll();
        gradeRepository.deleteAll();
        policyRepository.deleteAll();

        when(studentServiceClient.getStudent(1L)).thenReturn(
                new StudentSummary(1L, "Lucas Demo", "2026-001", "Active")
        );
        when(activityServiceClient.getActivity(10L)).thenReturn(
                new ActivitySummary(10L, "Prova 1", "EXAM", "PUBLISHED", 1L, 100L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("2.00"), LocalDate.of(2026, 3, 15))
        );
        when(activityServiceClient.getActivity(11L)).thenReturn(
                new ActivitySummary(11L, "Trabalho 1", "ASSIGNMENT", "PUBLISHED", 1L, 100L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("1.00"), LocalDate.of(2026, 4, 10))
        );
        when(activityServiceClient.getActivity(12L)).thenReturn(
                new ActivitySummary(12L, "Recuperação", "RECOVERY", "PUBLISHED", 1L, 100L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("1.00"), LocalDate.of(2026, 6, 20))
        );
        when(activityServiceClient.getActivity(13L)).thenReturn(
                new ActivitySummary(13L, "Cancelada", "QUIZ", "CANCELLED", 1L, 100L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("1.00"), LocalDate.of(2026, 5, 1))
        );
    }

    @Test
    void shouldApplyConfiguredPolicyRecordAuditHistoryEnforceOptimisticLockAndGenerateReportCard() throws Exception {
        // Configure grading policy for period 2026
        String manager = TestJwtFactory.managerBearer();
        mockMvc.perform(post("/grading-policies")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "POL-2026",
                                  "name": "School 2026 Weighted Policy",
                                  "academicPeriodId": 2026,
                                  "passingScore": 6.00,
                                  "averageStrategy": "WEIGHTED_AVERAGE",
                                  "recoveryStrategy": "REPLACE_IF_HIGHER",
                                  "roundingScale": 2,
                                  "roundingStrategy": "HALF_UP",
                                  "missingGradeAsZero": false
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.policyVersion").value(1));

        // Score above maxScore -> 400; cancelled activity -> 400
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 10, "score": 11.00 }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 13, "score": 7.00 }
                                """))
                .andExpect(status().isBadRequest());

        // Record exam grade as DRAFT (4.50, weight 2) and assignment as PUBLISHED (6.00, weight 1)
        MvcResult examRes = mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 10, "score": 4.50, "status": "DRAFT", "reason": "Initial marking" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(0))
                .andReturn();
        JsonNode examJson = objectMapper.readTree(examRes.getResponse().getContentAsString());
        Long examGradeId = examJson.get("id").asLong();

        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 11, "score": 6.00, "status": "PUBLISHED" }
                                """))
                .andExpect(status().isCreated());

        // Update exam grade to PUBLISHED with valid expectedVersion=0 -> version becomes 1
        mockMvc.perform(put("/grades/{id}", examGradeId)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "score": 4.50, "status": "PUBLISHED", "reason": "Reviewed and published", "expectedVersion": 0 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.version").value(1));

        // Stale update with expectedVersion=0 must fail with 409 Conflict
        mockMvc.perform(put("/grades/{id}", examGradeId)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "score": 9.00, "expectedVersion": 0 }
                                """))
                .andExpect(status().isConflict());

        // Audit history for examGradeId has 2 entries
        mockMvc.perform(get("/grades/{id}/history", examGradeId)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Regular weighted average = (4.5*2 + 6.0*1)/3 = 15/3 = 5.00 -> RECOVERY_REQUIRED
        mockMvc.perform(get("/report-cards/student/1?academicPeriodId=2026&publishedOnly=true")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentName").value("Lucas Demo"))
                .andExpect(jsonPath("$.subjects[0].regularAverage").value(5.00))
                .andExpect(jsonPath("$.subjects[0].academicResult").value("RECOVERY_REQUIRED"))
                .andExpect(jsonPath("$.subjects[0].policy.code").value("POL-2026"));

        // Record recovery score 7.50 -> REPLACE_IF_HIGHER -> finalAverage = 7.50 -> APPROVED
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 12, "score": 7.50, "status": "PUBLISHED" }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/report-cards/student/1?academicPeriodId=2026&publishedOnly=true")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallAverage").value(7.50))
                .andExpect(jsonPath("$.subjects[0].recoveryScore").value(7.50))
                .andExpect(jsonPath("$.subjects[0].finalAverage").value(7.50))
                .andExpect(jsonPath("$.subjects[0].academicResult").value("APPROVED"))
                .andExpect(jsonPath("$.subjects[0].publicationStatus").value("FINAL"));

        mockMvc.perform(get("/grades/student/1/average?academicPeriodId=2026&subjectId=100&publishedOnly=true")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.average").value(7.50));
    }

    @Test
    void shouldPreventDuplicateGradesUnderConcurrencyAndReturn503WhenDependencyDown() throws Exception {
        String payload = """
                { "studentId": 1, "activityId": 10, "score": 8.00, "status": "PUBLISHED" }
                """;
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Integer> task = () -> {
                gate.await();
                return mockMvc.perform(post("/grades")
                                .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn().getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }
        gate.countDown();
        int created = 0;
        int conflicts = 0;
        for (Future<Integer> f : futures) {
            int code = f.get();
            if (code == 201) {
                created++;
            } else if (code == 409) {
                conflicts++;
            }
        }
        pool.shutdown();
        assertEquals(1, created);
        assertEquals(threads - 1, conflicts);

        // External dependency unavailable -> 503
        when(activityServiceClient.getActivity(500L))
                .thenThrow(new ExternalServiceUnavailableException("activity-service down"));
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 500, "score": 8.00 }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void shouldSupportIdempotencyKeyExcusedFlagAndPartialSuccessBatch() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        when(studentServiceClient.getStudent(2L)).thenReturn(
                new StudentSummary(2L, "Ana Demo", "2026-002", "Active")
        );
        when(studentServiceClient.getStudent(3L)).thenReturn(
                new StudentSummary(3L, "Bruno Demo", "2026-003", "Active")
        );

        // 1. Excused with numeric score must fail (400)
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 10, "score": 5.00, "excused": true }
                                """))
                .andExpect(status().isBadRequest());

        // 2. Idempotency-Key deduplicates retried POST /grades without creating duplicate or 409
        MvcResult first = mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .header("Idempotency-Key", "idem-stu1-act10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 10, "score": null, "excused": true, "status": "PUBLISHED" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.excused").value(true))
                .andReturn();
        Long firstId = objectMapper.readTree(first.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .header("Idempotency-Key", "idem-stu1-act10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "studentId": 1, "activityId": 10, "score": null, "excused": true, "status": "PUBLISHED" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.excused").value(true));

        // 3. Batch endpoint persists valid items and reports invalid ones with 207 Multi-Status
        mockMvc.perform(post("/grades/batch")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    { "studentId": 2, "activityId": 10, "score": 8.50, "status": "DRAFT", "idempotencyKey": "batch-2-10" },
                                    { "studentId": 3, "activityId": 10, "score": 11.00, "status": "DRAFT", "idempotencyKey": "batch-3-10" }
                                  ]
                                }
                                """))
                .andExpect(status().isMultiStatus())
                .andExpect(jsonPath("$.totalCount").value(2))
                .andExpect(jsonPath("$.savedCount").value(1))
                .andExpect(jsonPath("$.failedCount").value(1))
                .andExpect(jsonPath("$.partialSuccess").value(true))
                .andExpect(jsonPath("$.saved[0].studentId").value(2))
                .andExpect(jsonPath("$.failed[0].studentId").value(3));

        // Confirmed item from partial batch remained saved in database
        assertEquals(2, gradeRepository.count());

        // Resending only the corrected failed item succeeds with 200 OK
        mockMvc.perform(post("/grades/batch")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    { "studentId": 3, "activityId": 10, "score": 9.00, "status": "DRAFT", "idempotencyKey": "batch-3-10" }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savedCount").value(1))
                .andExpect(jsonPath("$.failedCount").value(0));

        assertEquals(3, gradeRepository.count());
    }

    @Test
    void shouldExposeGradeAndReportCardEndpointsInOpenApiDocs() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/grades")))
                .andExpect(content().string(containsString("/grading-policies")))
                .andExpect(content().string(containsString("/report-cards/student/{studentId}")))
                .andExpect(content().string(containsString("/grades/student/{studentId}/average")));
    }
}
