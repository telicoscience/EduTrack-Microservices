package br.com.telico.notification_service.messaging;

import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.model.NotificationAudience;
import br.com.telico.notification_service.model.NotificationDeliveryStatus;
import br.com.telico.notification_service.repository.NotificationRepository;

@Service
public class NotificationEventProcessor {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventProcessor.class);

    private final NotificationRepository notificationRepository;
    private final MeterRegistry meterRegistry;

    public NotificationEventProcessor(NotificationRepository notificationRepository) {
        this(notificationRepository, null);
    }

    @Autowired
    public NotificationEventProcessor(NotificationRepository notificationRepository, MeterRegistry meterRegistry) {
        this.notificationRepository = notificationRepository;
        this.meterRegistry = meterRegistry;
        if (meterRegistry != null) {
            Counter.builder("edutrack_notifications_failed_total")
                    .description("Failed notification processing events without personal identifiers")
                    .tag("event_type", "unknown")
                    .register(meterRegistry);
            for (String type : new String[]{
                    RabbitMQConfig.ROUTING_GRADE_PUBLISHED,
                    RabbitMQConfig.ROUTING_GRADE_CREATED,
                    RabbitMQConfig.ROUTING_ACTIVITY_CREATED,
                    RabbitMQConfig.ROUTING_STUDENT_CREATED,
                    RabbitMQConfig.ROUTING_ATTENDANCE_ABSENT
            }) {
                Counter.builder("edutrack_notifications_processed_total")
                        .description("Notification event processing outcomes without personal identifiers")
                        .tag("event_type", type)
                        .tag("outcome", "delivered")
                        .register(meterRegistry);
                Counter.builder("edutrack_notifications_failed_total")
                        .description("Failed notification processing events without personal identifiers")
                        .tag("event_type", type)
                        .register(meterRegistry);
            }
        }
    }

    private void recordProcessedMetric(String eventType, String outcome) {
        if (meterRegistry != null) {
            Counter.builder("edutrack_notifications_processed_total")
                    .description("Notification event processing outcomes without personal identifiers")
                    .tag("event_type", sanitizeEventType(eventType))
                    .tag("outcome", outcome)
                    .register(meterRegistry)
                    .increment();
        }
    }

    private void recordFailedMetric(String eventType) {
        if (meterRegistry != null) {
            Counter.builder("edutrack_notifications_failed_total")
                    .description("Failed notification processing events without personal identifiers")
                    .tag("event_type", sanitizeEventType(eventType))
                    .register(meterRegistry)
                    .increment();
        }
    }

    private String sanitizeEventType(String eventType) {
        if (isBlank(eventType)) {
            return "unknown";
        }
        return switch (eventType.trim()) {
            case RabbitMQConfig.ROUTING_GRADE_PUBLISHED,
                 RabbitMQConfig.ROUTING_GRADE_CREATED,
                 RabbitMQConfig.ROUTING_ACTIVITY_CREATED,
                 RabbitMQConfig.ROUTING_STUDENT_CREATED,
                 RabbitMQConfig.ROUTING_ATTENDANCE_ABSENT -> eventType.trim();
            default -> "unsupported";
        };
    }

    @Transactional
    public Optional<Notification> process(EduTrackEventMessage event) {
        if (event == null || isBlank(event.eventId()) || isBlank(event.eventType())) {
            recordFailedMetric(event != null ? event.eventType() : null);
            throw new IllegalArgumentException("Event must contain non-blank eventId and eventType");
        }

        String eventId = event.eventId().trim();
        String eventType = event.eventType().trim();
        if (notificationRepository.existsByEventId(eventId)) {
            log.info("Skipping duplicate eventId={} eventType={}", eventId, eventType);
            recordProcessedMetric(eventType, "duplicate");
            return Optional.empty();
        }

        Notification notification;
        try {
            notification = buildNotification(eventId, event);
        } catch (RuntimeException ex) {
            recordFailedMetric(eventType);
            throw ex;
        }
        try {
            Notification saved = notificationRepository.saveAndFlush(notification);
            recordProcessedMetric(eventType, "delivered");
            log.info(
                    "[NOTIFICATION_DELIVERY] id={} eventId={} eventType={} audience={} status={}",
                    saved.getId(),
                    saved.getEventId(),
                    saved.getEventType(),
                    saved.getAudience(),
                    saved.getDeliveryStatus()
            );
            return Optional.of(saved);
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent duplicate detected for eventId={}, skipping safely", eventId);
            recordProcessedMetric(eventType, "duplicate");
            return Optional.empty();
        } catch (RuntimeException ex) {
            recordFailedMetric(eventType);
            throw ex;
        }
    }

    private Notification buildNotification(String eventId, EduTrackEventMessage event) {
        Notification notification = new Notification();
        notification.setEventId(eventId);
        notification.setEventType(event.eventType().trim());
        notification.setOccurredAt(event.occurredAt() != null ? event.occurredAt() : Instant.now());
        notification.setCreatedAt(Instant.now());
        notification.setDeliveryStatus(NotificationDeliveryStatus.DELIVERED);
        notification.setClassroomId(event.classroomId());
        notification.setSubjectId(event.subjectId());
        notification.setAcademicPeriodId(event.academicPeriodId());

        switch (event.eventType().trim()) {
            case RabbitMQConfig.ROUTING_GRADE_PUBLISHED -> populateGradePublished(notification, event);
            case RabbitMQConfig.ROUTING_GRADE_CREATED -> populateGradeCreated(notification, event);
            case RabbitMQConfig.ROUTING_ACTIVITY_CREATED -> populateActivityCreated(notification, event);
            case RabbitMQConfig.ROUTING_STUDENT_CREATED -> populateStudentCreated(notification, event);
            case RabbitMQConfig.ROUTING_ATTENDANCE_ABSENT -> populateAttendanceAbsent(notification, event);
            default -> throw new IllegalArgumentException("Unsupported eventType: " + event.eventType());
        }
        return notification;
    }

    private void populateGradePublished(Notification notification, EduTrackEventMessage event) {
        if (event.studentId() == null || event.gradeId() == null) {
            throw new IllegalArgumentException("grade.published requires studentId and gradeId");
        }
        if (event.status() != null && !"PUBLISHED".equalsIgnoreCase(event.status())) {
            throw new IllegalArgumentException("grade.published cannot process non-PUBLISHED status: " + event.status());
        }
        notification.setAudience(NotificationAudience.STUDENT_AND_GUARDIAN);
        notification.setStudentId(event.studentId());
        notification.setReferenceId(event.gradeId());
        String activityLabel = !isBlank(event.activityTitle()) ? event.activityTitle() : "Atividade #" + event.activityId();
        String scoreText = event.score() != null
                ? event.score() + (event.maxScore() != null ? " / " + event.maxScore() : "")
                : "sem nota lançada";
        notification.setTitle("Nota publicada: " + activityLabel);
        notification.setMessage("A nota da avaliação \"" + activityLabel + "\" foi publicada (" + scoreText + ").");
    }

    private void populateGradeCreated(Notification notification, EduTrackEventMessage event) {
        if (event.studentId() == null || event.gradeId() == null) {
            throw new IllegalArgumentException("grade.created requires studentId and gradeId");
        }
        // Internal staff audit event: never visible to students or guardians while in DRAFT
        notification.setAudience(NotificationAudience.STAFF_ONLY);
        notification.setStudentId(event.studentId());
        notification.setReferenceId(event.gradeId());
        String activityLabel = !isBlank(event.activityTitle()) ? event.activityTitle() : "Atividade #" + event.activityId();
        String statusLabel = !isBlank(event.status()) ? event.status() : "DRAFT";
        notification.setTitle("Nota registrada (" + statusLabel + "): " + activityLabel);
        notification.setMessage("Registro de nota #" + event.gradeId() + " para o estudante #" + event.studentId()
                + " em \"" + activityLabel + "\" com status " + statusLabel + ".");
    }

    private void populateActivityCreated(Notification notification, EduTrackEventMessage event) {
        if (event.activityId() == null) {
            throw new IllegalArgumentException("activity.created requires activityId");
        }
        notification.setAudience(NotificationAudience.STAFF_ONLY);
        notification.setReferenceId(event.activityId());
        String title = !isBlank(event.title()) ? event.title() : "Atividade #" + event.activityId();
        String due = event.dueDate() != null ? " com entrega em " + event.dueDate() : "";
        notification.setTitle("Nova atividade criada: " + title);
        notification.setMessage("Atividade \"" + title + "\" criada para a turma #" + event.classroomId() + due + ".");
    }

    private void populateStudentCreated(Notification notification, EduTrackEventMessage event) {
        if (event.studentId() == null) {
            throw new IllegalArgumentException("student.created requires studentId");
        }
        notification.setAudience(NotificationAudience.STAFF_ONLY);
        notification.setStudentId(event.studentId());
        notification.setReferenceId(event.studentId());
        String name = !isBlank(event.studentName()) ? event.studentName() : "Estudante #" + event.studentId();
        notification.setTitle("Novo estudante cadastrado: " + name);
        notification.setMessage("Estudante " + name + " (ID #" + event.studentId()
                + (isBlank(event.registration()) ? "" : ", matrícula " + event.registration()) + ") foi cadastrado.");
    }

    private void populateAttendanceAbsent(Notification notification, EduTrackEventMessage event) {
        if (event.studentId() == null) {
            throw new IllegalArgumentException("attendance.absent requires studentId");
        }
        notification.setAudience(NotificationAudience.STUDENT_AND_GUARDIAN);
        notification.setStudentId(event.studentId());
        notification.setReferenceId(event.studentId());
        String dateInfo = event.dueDate() != null ? " em " + event.dueDate() : "";
        notification.setTitle("Alerta de falta registrada" + dateInfo);
        notification.setMessage("Foi registrada ausência do estudante #" + event.studentId()
                + (event.classroomId() != null ? " na turma #" + event.classroomId() : "") + dateInfo + ".");
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
