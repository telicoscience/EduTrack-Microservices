package br.com.telico.notification_service.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Queue;

import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.model.NotificationAudience;
import br.com.telico.notification_service.model.NotificationDeliveryStatus;
import br.com.telico.notification_service.repository.NotificationRepository;

class NotificationEventProcessorTest {

    private NotificationRepository repository;
    private NotificationEventProcessor processor;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationRepository.class);
        processor = new NotificationEventProcessor(repository);
        when(repository.saveAndFlush(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(1L);
            return n;
        });
    }

    @Test
    void shouldCreateStudentAndGuardianNotificationForGradePublished() {
        EduTrackEventMessage event = new EduTrackEventMessage(
                "evt-grade-pub-1", "grade.published", Instant.now(),
                10L, null, null, null, null,
                20L, null, null, null,
                30L, "Prova de Matematica", new BigDecimal("9.50"), new BigDecimal("10.00"),
                1L, 2L, 3L, "PUBLISHED"
        );

        Optional<Notification> saved = processor.process(event);

        assertTrue(saved.isPresent());
        assertEquals(NotificationAudience.STUDENT_AND_GUARDIAN, saved.get().getAudience());
        assertEquals(NotificationDeliveryStatus.DELIVERED, saved.get().getDeliveryStatus());
        assertEquals(10L, saved.get().getStudentId());
        assertEquals(30L, saved.get().getReferenceId());
        assertTrue(saved.get().getTitle().contains("Prova de Matematica"));
    }

    @Test
    void shouldKeepGradeCreatedDraftAsStaffOnly() {
        EduTrackEventMessage event = new EduTrackEventMessage(
                "evt-grade-draft-1", "grade.created", Instant.now(),
                10L, null, null, null, null,
                20L, null, null, null,
                31L, "Trabalho Historia", new BigDecimal("8.00"), new BigDecimal("10.00"),
                1L, 2L, 3L, "DRAFT"
        );

        Optional<Notification> saved = processor.process(event);

        assertTrue(saved.isPresent());
        assertEquals(NotificationAudience.STAFF_ONLY, saved.get().getAudience());
    }

    @Test
    void shouldProcessActivityCreatedAndStudentCreatedAsStaffOnly() {
        EduTrackEventMessage activityEvent = new EduTrackEventMessage(
                "evt-act-1", "activity.created", Instant.now(),
                null, null, null, null, null,
                25L, "Seminario Ciencias", "PROJECT", LocalDate.of(2026, 6, 10),
                null, null, null, null,
                1L, 2L, 3L, "PUBLISHED"
        );
        EduTrackEventMessage studentEvent = new EduTrackEventMessage(
                "evt-stu-1", "student.created", Instant.now(),
                12L, "Beatriz Lima", "2026-012", "9th Grade", "A",
                null, null, null, null,
                null, null, null, null,
                null, null, null, null
        );

        Optional<Notification> n1 = processor.process(activityEvent);
        Optional<Notification> n2 = processor.process(studentEvent);

        assertTrue(n1.isPresent());
        assertEquals(NotificationAudience.STAFF_ONLY, n1.get().getAudience());
        assertTrue(n2.isPresent());
        assertEquals(NotificationAudience.STAFF_ONLY, n2.get().getAudience());
    }

    @Test
    void shouldSkipDuplicateEventIdForIdempotency() {
        when(repository.existsByEventId("evt-dup-1")).thenReturn(true);

        EduTrackEventMessage duplicate = new EduTrackEventMessage(
                "evt-dup-1", "grade.published", Instant.now(),
                10L, null, null, null, null,
                20L, null, null, null,
                30L, "Prova", new BigDecimal("9.00"), new BigDecimal("10.00"),
                1L, 2L, 3L, "PUBLISHED"
        );

        Optional<Notification> result = processor.process(duplicate);

        assertTrue(result.isEmpty());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectInvalidOrDraftGradePublishedEventsSoRetryAndDlqTrigger() {
        EduTrackEventMessage missingId = new EduTrackEventMessage(
                "", "grade.published", Instant.now(),
                10L, null, null, null, null,
                null, null, null, null,
                30L, "Prova", null, null,
                1L, 2L, 3L, "PUBLISHED"
        );
        EduTrackEventMessage draftPublished = new EduTrackEventMessage(
                "evt-bad-draft", "grade.published", Instant.now(),
                10L, null, null, null, null,
                20L, null, null, null,
                30L, "Prova", new BigDecimal("7.00"), new BigDecimal("10.00"),
                1L, 2L, 3L, "DRAFT"
        );
        EduTrackEventMessage unknownType = new EduTrackEventMessage(
                "evt-unknown", "unknown.event", Instant.now(),
                null, null, null, null, null,
                null, null, null, null,
                null, null, null, null,
                null, null, null, null
        );

        assertThrows(IllegalArgumentException.class, () -> processor.process(missingId));
        assertThrows(IllegalArgumentException.class, () -> processor.process(draftPublished));
        assertThrows(IllegalArgumentException.class, () -> processor.process(unknownType));
    }

    @Test
    void shouldConfigureDeadLetterExchangeAndRoutingKeyOnMainQueue() {
        RabbitMQConfig config = new RabbitMQConfig();
        Queue queue = config.notificationsQueue(
                "edutrack.notifications.queue",
                "edutrack.dlx",
                "edutrack.notifications.dlq"
        );

        assertTrue(queue.isDurable());
        assertEquals("edutrack.dlx", queue.getArguments().get("x-dead-letter-exchange"));
        assertEquals("edutrack.notifications.dlq", queue.getArguments().get("x-dead-letter-routing-key"));
    }
}
