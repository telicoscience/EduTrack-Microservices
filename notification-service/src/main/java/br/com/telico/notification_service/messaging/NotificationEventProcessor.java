package br.com.telico.notification_service.messaging;

import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.model.NotificationAudience;
import br.com.telico.notification_service.model.NotificationDeliveryStatus;
import br.com.telico.notification_service.repository.NotificationRepository;

@Service
public class NotificationEventProcessor {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventProcessor.class);

    private final NotificationRepository notificationRepository;

    public NotificationEventProcessor(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public Optional<Notification> process(EduTrackEventMessage event) {
        if (event == null || isBlank(event.eventId()) || isBlank(event.eventType())) {
            throw new IllegalArgumentException("Event must contain non-blank eventId and eventType");
        }

        String eventId = event.eventId().trim();
        if (notificationRepository.existsByEventId(eventId)) {
            log.info("Skipping duplicate eventId={} eventType={}", eventId, event.eventType());
            return Optional.empty();
        }

        Notification notification = buildNotification(eventId, event);
        try {
            Notification saved = notificationRepository.saveAndFlush(notification);
            log.info(
                    "[NOTIFICATION_DELIVERY] id={} eventId={} eventType={} audience={} studentId={} status={} title=\"{}\"",
                    saved.getId(),
                    saved.getEventId(),
                    saved.getEventType(),
                    saved.getAudience(),
                    saved.getStudentId(),
                    saved.getDeliveryStatus(),
                    saved.getTitle()
            );
            return Optional.of(saved);
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent duplicate detected for eventId={}, skipping safely", eventId);
            return Optional.empty();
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

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
