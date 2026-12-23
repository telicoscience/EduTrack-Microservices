package br.com.telico.classroom_service.integration;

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

import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class ClassroomCrudAndOpenApiRegressionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private TeachingAssignmentRepository teachingAssignmentRepository;

    @Autowired
    private ClassroomRepository classroomRepository;

    @BeforeEach
    void setUp() {
        enrollmentRepository.deleteAll();
        teachingAssignmentRepository.deleteAll();
        classroomRepository.deleteAll();
    }

    @Test
    void shouldExecuteFullClassroomCrudWithoutRegression() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        MvcResult created = mockMvc.perform(post("/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "A",
                                  "grade": "8th Grade",
                                  "schoolYear": 2026,
                                  "shift": "Morning",
                                  "capacity": 30
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("A"))
                .andReturn();

        Long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/classrooms/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "B",
                                  "grade": "8th Grade",
                                  "schoolYear": 2026,
                                  "shift": "Afternoon",
                                  "capacity": 28,
                                  "schoolCode": "SCH-01"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("B"))
                .andExpect(jsonPath("$.schoolCode").value("SCH-01"));

        mockMvc.perform(delete("/classrooms/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk());

        mockMvc.perform(get("/classrooms/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Classroom not found"));
    }

    @Test
    void shouldExposeAllSprint6AcademicEndpointsInOpenApiDocs() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/classrooms")))
                .andExpect(content().string(containsString("/subjects")))
                .andExpect(content().string(containsString("/academic-periods")))
                .andExpect(content().string(containsString("/teachers")))
                .andExpect(content().string(containsString("/teaching-assignments")))
                .andExpect(content().string(containsString("/enrollments")));
    }
}
