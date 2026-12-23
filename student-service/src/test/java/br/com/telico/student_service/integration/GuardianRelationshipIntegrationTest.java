package br.com.telico.student_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.GuardianRepository;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;
import br.com.telico.student_service.repository.StudentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class GuardianRelationshipIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private GuardianStudentRelationshipRepository relationshipRepository;

    @Autowired
    private GuardianRepository guardianRepository;

    @Autowired
    private StudentRepository studentRepository;

    private Student studentA;
    private Student studentB;

    @BeforeEach
    void setUp() {
        relationshipRepository.deleteAll();
        guardianRepository.deleteAll();
        studentRepository.deleteAll();

        studentA = studentRepository.save(new Student(
                null, "Lucas Demo", "00000000001", "2026-001", "8th Grade", "A", "Morning",
                "Active", "Maria Demo", 8.5, 95.0
        ));
        studentB = studentRepository.save(new Student(
                null, "Sofia Demo", "00000000002", "2026-002", "6th Grade", "B", "Morning",
                "Active", "Maria Demo", 9.0, 98.0
        ));
    }

    @Test
    void shouldSupportManyToManyGuardianStudentLinksAndRevocationAudit() throws Exception {
        Long motherId = createGuardian("Maria Demo", "maria@demo.example");
        Long fatherId = createGuardian("Carlos Demo", "carlos@demo.example");

        // One guardian linked to two students
        Long rel1 = createRelationship(motherId, studentA.getId(), "MOTHER", true);
        createRelationship(motherId, studentB.getId(), "MOTHER", true);

        // One student linked to two guardians
        createRelationship(fatherId, studentA.getId(), "FATHER", false);

        // Duplicate active link must fail with 409
        mockMvc.perform(post("/guardian-relationships")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "guardianId": %d,
                                  "studentId": %d,
                                  "relationshipType": "MOTHER"
                                }
                                """.formatted(motherId, studentA.getId())))
                .andExpect(status().isConflict());

        // Guardian's dependents list returns 2 active students
        mockMvc.perform(get("/guardians/{id}/students?activeOnly=true", motherId)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Student A's guardians list returns 2 active guardians
        mockMvc.perform(get("/students/{id}/guardians?activeOnly=true", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Revoke relationship 1 -> active guardians drops to 1, full history remains 2
        mockMvc.perform(patch("/guardian-relationships/{id}/revoke", rel1)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "reason": "Updated authorization document" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"))
                .andExpect(jsonPath("$.revocationReason").value("Updated authorization document"));

        mockMvc.perform(get("/students/{id}/guardians?activeOnly=true", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/students/{id}/guardians", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Re-linking after revocation succeeds and preserves revoked history (now 3 rows total, 2 active)
        createRelationship(motherId, studentA.getId(), "MOTHER", true);
        mockMvc.perform(get("/students/{id}/guardians?activeOnly=true", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/students/{id}/guardians", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        // Deleting student with existing guardian relationships must return 409 Conflict instead of 500
        mockMvc.perform(delete("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shouldPreventConcurrentDuplicateActiveGuardianRelationships() throws Exception {
        Long guardianId = createGuardian("Concurrent Guardian", "conc@demo.example");
        String payload = """
                {
                  "guardianId": %d,
                  "studentId": %d,
                  "relationshipType": "LEGAL_GUARDIAN",
                  "primaryGuardian": true
                }
                """.formatted(guardianId, studentA.getId());

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Integer> task = () -> {
                gate.await();
                return mockMvc.perform(post("/guardian-relationships")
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
            int status = f.get();
            if (status == 201) {
                created++;
            } else if (status == 409) {
                conflicts++;
            }
        }
        pool.shutdown();

        assertEquals(1, created);
        assertEquals(threads - 1, conflicts);
    }

    @Test
    void shouldPreserveExistingStudentCrudContractWithoutRegression() throws Exception {
        mockMvc.perform(get("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lucas Demo"))
                .andExpect(jsonPath("$.guardianName").value("Maria Demo"))
                .andExpect(jsonPath("$.classGroup").value("A"));
    }

    private Long createGuardian(String name, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/guardians")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "email": "%s",
                                  "phone": "11999990000"
                                }
                                """.formatted(name, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private Long createRelationship(Long guardianId, Long studentId, String type, boolean primary) throws Exception {
        MvcResult result = mockMvc.perform(post("/guardian-relationships")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "guardianId": %d,
                                  "studentId": %d,
                                  "relationshipType": "%s",
                                  "primaryGuardian": %s
                                }
                                """.formatted(guardianId, studentId, type, primary)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
