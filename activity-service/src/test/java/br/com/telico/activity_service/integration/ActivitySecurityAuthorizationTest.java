package br.com.telico.activity_service.integration;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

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

import br.com.telico.activity_service.client.ClassroomServiceClient;
import br.com.telico.activity_service.client.ClassroomServiceClient.AcademicPeriodSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.ClassroomSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.SubjectSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.activity_service.repository.ActivityRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ActivitySecurityAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ActivityRepository activityRepository;

    @MockitoBean
    private ClassroomServiceClient classroomServiceClient;

    @BeforeEach
    void setUp() {
        activityRepository.deleteAll();
        when(classroomServiceClient.getClassroom(1L)).thenReturn(
                new ClassroomSummary(1L, "A", "8th Grade", 2026, "Morning", "SCH-01")
        );
        when(classroomServiceClient.getSubject(2L)).thenReturn(
                new SubjectSummary(2L, "MAT-101", "Mathematics", true)
        );
        when(classroomServiceClient.getAcademicPeriod(3L)).thenReturn(
                new AcademicPeriodSummary(
                        3L, "2026-S1", "1st Semester", 2026,
                        LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30), "ACTIVE"
                )
        );
        when(classroomServiceClient.getTeachingAssignment(4L)).thenReturn(
                new TeachingAssignmentSummary(4L, 10L, 1L, 2L, 3L, "ACTIVE")
        );
    }

    @Test
    void enforcesTeacherAssignmentScopeAndHidesDraftsFromStudentsAndGuardians() throws Exception {
        String teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", 10L);
        String studentToken = TestJwtFactory.bearer("301", "lucas@edutrack.local", "Lucas", "STUDENT", 1L);
        String guardianToken = TestJwtFactory.bearer("401", "maria@edutrack.local", "Maria", "GUARDIAN", 1L);

        // Unauthenticated -> 401
        mockMvc.perform(get("/activities"))
                .andExpect(status().isUnauthorized());

        // Teacher assigned to (classroom=1, subject=2, period=3, assignment=4)
        when(classroomServiceClient.getCurrentTeacherActiveAssignments()).thenReturn(
                List.of(new TeachingAssignmentSummary(4L, 10L, 1L, 2L, 3L, "ACTIVE"))
        );

        // Assigned teacher creates DRAFT activity -> 201
        MvcResult draftRes = mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Prova Secreta",
                                  "type": "EXAM",
                                  "status": "DRAFT",
                                  "classroomId": 1,
                                  "subjectId": 2,
                                  "academicPeriodId": 3,
                                  "teachingAssignmentId": 4,
                                  "maxScore": 10.00,
                                  "dueDate": "2026-04-15"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long draftId = objectMapper.readTree(draftRes.getResponse().getContentAsString()).get("id").asLong();

        // Teacher attempting to create activity in UNASSIGNED classroom 99 -> 403
        mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Prova Outra Turma",
                                  "type": "EXAM",
                                  "classroomId": 99,
                                  "subjectId": 2,
                                  "academicPeriodId": 3,
                                  "maxScore": 10.00,
                                  "dueDate": "2026-04-15"
                                }
                                """))
                .andExpect(status().isForbidden());

        // Student and Guardian cannot create activities (403) and cannot view DRAFT activity (403)
        mockMvc.perform(post("/activities")
                        .header(HttpHeaders.AUTHORIZATION, studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Self Activity",
                                  "type": "EXAM",
                                  "classroomId": 1,
                                  "subjectId": 2,
                                  "academicPeriodId": 3,
                                  "maxScore": 10.00,
                                  "dueDate": "2026-04-15"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/activities/{id}", draftId)
                        .header(HttpHeaders.AUTHORIZATION, studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/activities")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
