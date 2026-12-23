package br.com.telico.student_service.integration;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

import br.com.telico.student_service.repository.GuardianRepository;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;
import br.com.telico.student_service.repository.StudentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class StudentCrudAndOpenApiRegressionTest {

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

    @BeforeEach
    void setUp() {
        relationshipRepository.deleteAll();
        guardianRepository.deleteAll();
        studentRepository.deleteAll();
    }

    @Test
    void shouldExecuteFullStudentCrudAndSearchWithoutRegression() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        MvcResult created = mockMvc.perform(post("/students")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Beatriz Demo",
                                  "cpf": "00000000099",
                                  "registration": "2026-099",
                                  "grade": "7th Grade",
                                  "classGroup": "B",
                                  "shift": "Afternoon",
                                  "status": "Active",
                                  "guardianName": "Helena Demo",
                                  "averageScore": 8.9,
                                  "attendanceRate": 97.5
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Beatriz Demo"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/students/search?name=beatriz")
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(put("/students/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Beatriz Updated",
                                  "cpf": "00000000099",
                                  "registration": "2026-099",
                                  "grade": "7th Grade",
                                  "classGroup": "B",
                                  "shift": "Afternoon",
                                  "status": "Active",
                                  "guardianName": "Helena Demo",
                                  "averageScore": 9.2,
                                  "attendanceRate": 98.0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Beatriz Updated"));

        mockMvc.perform(delete("/students/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk());

        mockMvc.perform(get("/students/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldExposeSprint6EndpointsInOpenApiDocs() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/students")))
                .andExpect(content().string(containsString("/guardians")))
                .andExpect(content().string(containsString("/guardian-relationships")));
    }
}
