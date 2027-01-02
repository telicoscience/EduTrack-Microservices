package br.com.telico.notification_service.integration;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;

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

import br.com.telico.notification_service.client.ClassroomServiceClient;
import br.com.telico.notification_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.notification_service.client.StudentServiceClient;
import br.com.telico.notification_service.messaging.EduTrackEventMessage;
import br.com.telico.notification_service.messaging.NotificationEventConsumer;
import br.com.telico.notification_service.repository.NotificationPreferenceRepository;
import br.com.telico.notification_service.repository.NotificationRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnnouncementAndPreferenceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationEventConsumer eventConsumer;

    @Autowired
    private NotificationPreferenceRepository preferenceRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    @MockitoBean
    private ClassroomServiceClient classroomServiceClient;

    private String managerToken;
    private String teacherToken;
    private String guardianToken;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        preferenceRepository.deleteAll();
        managerToken = TestJwtFactory.managerBearer();
        teacherToken = TestJwtFactory.bearer("201", "helena@edutrack.local", "Prof. Helena", "TEACHER", 1L);
        guardianToken = TestJwtFactory.bearer("401", "maria@edutrack.local", "Maria Guardian", "GUARDIAN", 40L);
    }

    @Test
    void enforcesManagerOnlyAnnouncementPublishingAndExcludesRevokedGuardians() throws Exception {
        // Non-manager cannot publish announcements
        mockMvc.perform(post("/notifications/announcements")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Unauthorized", "message": "Blocked", "scope": "SCHOOL_ALL" }
                                """))
                .andExpect(status().isForbidden());

        // CLASSROOM_SCOPE requires classroomId
        mockMvc.perform(post("/notifications/announcements")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Missing class", "message": "Needs classroomId", "scope": "CLASSROOM_SCOPE" }
                                """))
                .andExpect(status().isBadRequest());

        // Manager publishes SCHOOL_ALL announcement
        MvcResult schoolRes = mockMvc.perform(post("/notifications/announcements")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Reuniao Pedagogica",
                                  "message": "Sexta-feira as 18h no auditorio.",
                                  "scope": "SCHOOL_ALL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("announcement.published"))
                .andExpect(jsonPath("$.audience").value("SCHOOL_ALL"))
                .andReturn();
        long schoolAnnouncementId = objectMapper.readTree(schoolRes.getResponse().getContentAsString()).get("id").asLong();

        // Manager publishes CLASSROOM_SCOPE announcement for classroom 10
        MvcResult classRes = mockMvc.perform(post("/notifications/announcements")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Visita ao Museu - Turma 8A",
                                  "message": "Trazer autorizacao assinada.",
                                  "scope": "CLASSROOM_SCOPE",
                                  "classroomId": 10
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classroomId").value(10))
                .andReturn();
        long classAnnouncementId = objectMapper.readTree(classRes.getResponse().getContentAsString()).get("id").asLong();

        // Active guardian sees announcements and records readAt receipt
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of(100L));
        mockMvc.perform(get("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(patch("/notifications/" + schoolAnnouncementId + "/read")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        // Revoked guardian (empty active student set) sees ZERO notices and gets 403 by ID
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of());
        mockMvc.perform(get("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/notifications/" + schoolAnnouncementId)
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isForbidden());

        // Teacher assigned only to classroom 99 sees SCHOOL_ALL but gets 403 on classroom 10 notice
        when(classroomServiceClient.getCurrentTeacherActiveAssignments()).thenReturn(
                List.of(new TeachingAssignmentSummary(1L, 1L, 99L, 5L, 2L, "ACTIVE"))
        );
        mockMvc.perform(get("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/notifications/" + classAnnouncementId)
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void persistsCallerDeliveryPreferencesWithOptInExternalChannelsDisabled() throws Exception {
        // Default preferences have emailOptIn=false, pushOptIn=false, externalChannelsActive=false
        mockMvc.perform(get("/notifications/preferences")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("401"))
                .andExpect(jsonPath("$.inAppEnabled").value(true))
                .andExpect(jsonPath("$.emailOptIn").value(false))
                .andExpect(jsonPath("$.pushOptIn").value(false))
                .andExpect(jsonPath("$.externalChannelsActive").value(false));

        // Caller updates preferences
        mockMvc.perform(put("/notifications/preferences")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inAppEnabled": true,
                                  "announcementsEnabled": false,
                                  "gradeAlertsEnabled": true,
                                  "emailOptIn": true,
                                  "pushOptIn": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.announcementsEnabled").value(false))
                .andExpect(jsonPath("$.emailOptIn").value(true))
                .andExpect(jsonPath("$.externalChannelsActive").value(false));

        // Persisted state is returned on next GET
        mockMvc.perform(get("/notifications/preferences")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.announcementsEnabled").value(false))
                .andExpect(jsonPath("$.emailOptIn").value(true));
    }

    @Test
    void deliversAttendanceAbsentAlertToActiveGuardianAndExcludesRevokedGuardian() throws Exception {
        eventConsumer.onEvent(new EduTrackEventMessage(
                "evt-abs-100", "attendance.absent", java.time.Instant.now(),
                100L, null, null, null, null,
                null, null, null, java.time.LocalDate.of(2026, 4, 20),
                null, null, null, null,
                10L, null, 1L, "ABSENT"
        ));

        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of(100L));
        mockMvc.perform(get("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].eventType").value("attendance.absent"));

        // Revoked guardian sees zero absence alerts
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of());
        mockMvc.perform(get("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, guardianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
