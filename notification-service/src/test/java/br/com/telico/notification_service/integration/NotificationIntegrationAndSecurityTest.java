package br.com.telico.notification_service.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.telico.notification_service.client.ClassroomServiceClient;
import br.com.telico.notification_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.notification_service.client.StudentServiceClient;
import br.com.telico.notification_service.messaging.EduTrackEventMessage;
import br.com.telico.notification_service.messaging.NotificationEventConsumer;
import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.repository.NotificationRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationIntegrationAndSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NotificationEventConsumer eventConsumer;

    @Autowired
    private NotificationRepository notificationRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    @MockitoBean
    private ClassroomServiceClient classroomServiceClient;

    private Notification student10Published;
    private Notification student10DraftAudit;
    private Notification student20Published;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();

        eventConsumer.onEvent(new EduTrackEventMessage(
                "evt-10-pub", "grade.published", Instant.now(),
                10L, null, null, null, null,
                100L, null, null, null,
                501L, "Prova Matematica", new BigDecimal("9.25"), new BigDecimal("10.00"),
                1L, 2L, 3L, "PUBLISHED"
        ));
        eventConsumer.onEvent(new EduTrackEventMessage(
                "evt-10-draft", "grade.created", Instant.now(),
                10L, null, null, null, null,
                101L, null, null, null,
                502L, "Trabalho Rascunho", new BigDecimal("6.00"), new BigDecimal("10.00"),
                1L, 2L, 3L, "DRAFT"
        ));
        eventConsumer.onEvent(new EduTrackEventMessage(
                "evt-20-pub", "grade.published", Instant.now(),
                20L, null, null, null, null,
                102L, null, null, null,
                503L, "Prova Historia", new BigDecimal("8.50"), new BigDecimal("10.00"),
                9L, 8L, 3L, "PUBLISHED"
        ));

        student10Published = notificationRepository.findByEventId("evt-10-pub").orElseThrow();
        student10DraftAudit = notificationRepository.findByEventId("evt-10-draft").orElseThrow();
        student20Published = notificationRepository.findByEventId("evt-20-pub").orElseThrow();
    }

    @Test
    void shouldRequireAuthenticationForNotificationsAndExposeOpenApi() throws Exception {
        mockMvc.perform(get("/notifications"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/notifications']").exists())
                .andExpect(jsonPath("$.paths['/notifications/{id}/read']").exists());
    }

    @Test
    void shouldEnforceIdempotencyWhenSameEventIsConsumedTwice() {
        long countBefore = notificationRepository.count();

        eventConsumer.onEvent(new EduTrackEventMessage(
                "evt-10-pub", "grade.published", Instant.now(),
                10L, null, null, null, null,
                100L, null, null, null,
                501L, "Prova Matematica", new BigDecimal("9.25"), new BigDecimal("10.00"),
                1L, 2L, 3L, "PUBLISHED"
        ));

        assertEquals(countBefore, notificationRepository.count());
    }

    @Test
    void shouldRestrictStudentToOwnPublishedNotificationsAndAllowMarkAsRead() throws Exception {
        when(studentServiceClient.getCurrentStudentId()).thenReturn(10L);
        String studentJwt = TestJwtFactory.bearer("101", "lucas@edutrack.local", "Lucas", "STUDENT", 10L);

        // Sees only own grade.published (never DRAFT audit or student 20)
        mockMvc.perform(get("/notifications").header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventId").value("evt-10-pub"))
                .andExpect(jsonPath("$[0].read").value(false));

        // Unread count starts at 1
        mockMvc.perform(get("/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        // Blocked from another student's notifications and from DRAFT staff audit notification
        mockMvc.perform(get("/notifications?studentId=20").header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/notifications/{id}", student20Published.getId()).header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/notifications/{id}", student10DraftAudit.getId()).header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isForbidden());

        // Can mark own notification as read
        mockMvc.perform(patch("/notifications/{id}/read", student10Published.getId())
                        .header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.readByUserId").value("101"));

        mockMvc.perform(get("/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    void shouldEnforceActiveGuardianLinkAndRevokeAccessImmediately() throws Exception {
        String guardianJwt = TestJwtFactory.bearer("201", "maria@edutrack.local", "Maria", "GUARDIAN", 1L);

        // Active guardian for student 10 sees student 10's published notification only
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of(10L));
        mockMvc.perform(get("/notifications").header(HttpHeaders.AUTHORIZATION, guardianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventId").value("evt-10-pub"));

        // Cannot access unrelated student 20
        mockMvc.perform(get("/notifications?studentId=20").header(HttpHeaders.AUTHORIZATION, guardianJwt))
                .andExpect(status().isForbidden());

        // After relationship revocation in student-service -> active dependents set is empty
        when(studentServiceClient.getCurrentGuardianActiveStudentIds()).thenReturn(Set.of());
        mockMvc.perform(get("/notifications").header(HttpHeaders.AUTHORIZATION, guardianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/notifications/{id}", student10Published.getId())
                        .header(HttpHeaders.AUTHORIZATION, guardianJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldScopeTeacherToAssignedClassesAndAllowManagerFullVisibility() throws Exception {
        String teacherJwt = TestJwtFactory.bearer("301", "prof@edutrack.local", "Prof. Carlos", "TEACHER", 5L);
        when(classroomServiceClient.getCurrentTeacherActiveAssignments()).thenReturn(List.of(
                new TeachingAssignmentSummary(1L, 5L, 1L, 2L, 3L, "ACTIVE")
        ));

        // Teacher assigned to (classroom=1, subject=2, period=3) sees student 10's 2 notifications, not classroom 9
        mockMvc.perform(get("/notifications").header(HttpHeaders.AUTHORIZATION, teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/notifications/{id}", student20Published.getId())
                        .header(HttpHeaders.AUTHORIZATION, teacherJwt))
                .andExpect(status().isForbidden());

        // Manager sees all 3 notifications
        mockMvc.perform(get("/notifications").header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }
}
