package br.com.telico.student_service.integration;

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
        mockMvc.perform(get("/guardians/{id}/students?activeOnly=true", motherId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Student A's guardians list returns 2 active guardians
        mockMvc.perform(get("/students/{id}/guardians?activeOnly=true", studentA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Revoke relationship 1 -> active guardians drops to 1, full history remains 2
        mockMvc.perform(patch("/guardian-relationships/{id}/revoke", rel1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "reason": "Updated authorization document" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"))
                .andExpect(jsonPath("$.revocationReason").value("Updated authorization document"));

        mockMvc.perform(get("/students/{id}/guardians?activeOnly=true", studentA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/students/{id}/guardians", studentA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void shouldPreserveExistingStudentCrudContractWithoutRegression() throws Exception {
        mockMvc.perform(get("/students/{id}", studentA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lucas Demo"))
                .andExpect(jsonPath("$.guardianName").value("Maria Demo"))
                .andExpect(jsonPath("$.classGroup").value("A"));
    }

    private Long createGuardian(String name, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/guardians")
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
