package br.com.telico.student_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.DataAccessAuditLogRepository;
import br.com.telico.student_service.repository.GuardianRepository;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;
import br.com.telico.student_service.repository.StudentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LgpdAuditAndOffboardingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private GuardianRepository guardianRepository;
    @Autowired
    private GuardianStudentRelationshipRepository relationshipRepository;
    @Autowired
    private DataAccessAuditLogRepository auditLogRepository;

    private Student student;
    private String managerToken;
    private String teacherToken;

    @BeforeEach
    void setUp() {
        relationshipRepository.deleteAll();
        guardianRepository.deleteAll();
        studentRepository.deleteAll();
        auditLogRepository.deleteAll();

        student = studentRepository.save(new Student(
                null, "Maria Exit Test", "00000000999", "2026-EXIT-1", "8th Grade", "A", "Morning",
                "Active", "Joao Guardian", 8.0, 95.0
        ));
        managerToken = TestJwtFactory.managerBearer();
        teacherToken = TestJwtFactory.bearer("201", "teacher@edutrack.local", "Prof. Helena", "TEACHER", 1L);
    }

    @Test
    void enforcesManagerOnlyRbacRecordsAuditTrailAndSupportsTwoStepLgpdOffboarding() throws Exception {
        // Non-manager gets 403
        mockMvc.perform(get("/students/audit-logs")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/students/" + student.getId() + "/lgpd/export")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isForbidden());

        // Portability export succeeds for manager and logs audit entry
        mockMvc.perform(get("/students/" + student.getId() + "/lgpd/export")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(student.getId()))
                .andExpect(jsonPath("$.registration").value("2026-EXIT-1"))
                .andExpect(jsonPath("$.auditEntriesCount").value(1));

        // Anonymization without confirmAnonymization=true is rejected (400)
        mockMvc.perform(post("/students/" + student.getId() + "/lgpd/anonymize")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "confirmAnonymization": false, "reason": "Exit" }
                                """))
                .andExpect(status().isBadRequest());

        // Confirmed two-step anonymization scrubs PII while preserving student_id
        mockMvc.perform(post("/students/" + student.getId() + "/lgpd/anonymize")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "confirmAnonymization": true, "reason": "Institutional offboarding request #42" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANONYMIZED"));

        Student updated = studentRepository.findById(student.getId()).orElseThrow();
        assertThat(updated.getCpf()).isNull();
        assertThat(updated.getGuardianName()).isNull();
        assertThat(updated.getName()).startsWith("ANONYMIZED STUDENT #");
        assertThat(auditLogRepository.findByEntityTypeAndEntityIdOrderByOccurredAtDescIdDesc("STUDENT", student.getId()))
                .hasSize(2);
    }
}
