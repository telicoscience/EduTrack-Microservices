package br.com.telico.student_service.integration;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.GuardianRepository;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;
import br.com.telico.student_service.repository.StudentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudentSecurityAuthorizationTest {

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

        Student a = new Student(
                null, "Lucas Demo", "12345678901", "2026-001", "8th Grade", "A", "Morning",
                "Active", "Maria Demo", 8.5, 95.0
        );
        a.setIdentityUserId("301");
        studentA = studentRepository.save(a);

        Student b = new Student(
                null, "Sofia Demo", "98765432109", "2026-002", "6th Grade", "B", "Morning",
                "Active", "Carlos Demo", 9.0, 98.0
        );
        b.setIdentityUserId("302");
        studentB = studentRepository.save(b);
    }

    @Test
    void rejectsUnauthenticatedAndTamperedRequests() throws Exception {
        mockMvc.perform(get("/students"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesPiiMinimizationAndReadOnlyForTeachers() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        String teacher = TestJwtFactory.bearer("201", "teacher@edutrack.local", "Prof. Helena", "TEACHER", 1L);

        // Manager receives full CPF
        mockMvc.perform(get("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cpf").value("12345678901"));

        // Teacher receives student without CPF
        mockMvc.perform(get("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lucas Demo"))
                .andExpect(jsonPath("$.cpf").value(nullValue()));

        // Manager can search students; teacher cannot mutate students, search all students, or access guardian directory
        mockMvc.perform(get("/students/search?name=Lucas")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/students/search?name=Lucas")
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/students")
                        .header(HttpHeaders.AUTHORIZATION, teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Unauthorized Student" }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/guardians")
                        .header(HttpHeaders.AUTHORIZATION, teacher))
                .andExpect(status().isForbidden());
    }

    @Test
    void restrictsStudentToOwnProfileWithMaskedCpf() throws Exception {
        String studentAToken = TestJwtFactory.bearer("301", "lucas@edutrack.local", "Lucas Demo", "STUDENT", studentA.getId());

        mockMvc.perform(get("/students/me")
                        .header(HttpHeaders.AUTHORIZATION, studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(studentA.getId()))
                .andExpect(jsonPath("$.cpf").value("***.***.***-01"));

        mockMvc.perform(get("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cpf").value("***.***.***-01"));

        // Cannot read another student's profile or search all students
        mockMvc.perform(get("/students/{id}", studentB.getId())
                        .header(HttpHeaders.AUTHORIZATION, studentAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/students/search?name=Sofia")
                        .header(HttpHeaders.AUTHORIZATION, studentAToken))
                .andExpect(status().isForbidden());

        // Listing /students returns only own student
        mockMvc.perform(get("/students")
                        .header(HttpHeaders.AUTHORIZATION, studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(studentA.getId()));
    }

    @Test
    void enforcesGuardianActiveLinkAndImmediateRevocation() throws Exception {
        String manager = TestJwtFactory.managerBearer();

        MvcResult guardianRes = mockMvc.perform(post("/guardians")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Maria Demo",
                                  "email": "maria@edutrack.local",
                                  "phone": "11999990000",
                                  "identityUserId": "401"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long guardianId = objectMapper.readTree(guardianRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult relRes = mockMvc.perform(post("/guardian-relationships")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "guardianId": %d,
                                  "studentId": %d,
                                  "relationshipType": "MOTHER",
                                  "primaryGuardian": true
                                }
                                """.formatted(guardianId, studentA.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        Long relationshipId = objectMapper.readTree(relRes.getResponse().getContentAsString()).get("id").asLong();

        String guardianToken = TestJwtFactory.bearer("401", "maria@edutrack.local", "Maria Demo", "GUARDIAN", guardianId);

        // Guardian sees linked dependent with masked CPF
        mockMvc.perform(get("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cpf").value("***.***.***-01"));

        mockMvc.perform(get("/guardians/me/students")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].studentId").value(studentA.getId()));

        // Guardian CANNOT access unlinked student B, search students, or mutate records
        mockMvc.perform(get("/students/{id}", studentB.getId())
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/students/search?name=Lucas")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());

        // Revoke relationship -> access to student A is immediately denied (403)
        mockMvc.perform(patch("/guardian-relationships/{id}/revoke", relationshipId)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "reason": "Custody revoked" }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/students/{id}", studentA.getId())
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/guardians/me/students")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
