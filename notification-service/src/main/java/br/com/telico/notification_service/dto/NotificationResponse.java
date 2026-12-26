package br.com.telico.notification_service.dto;

import java.time.Instant;

import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.model.NotificationAudience;
import br.com.telico.notification_service.model.NotificationDeliveryStatus;

public record NotificationResponse(
        Long id,
        String eventId,
        String eventType,
        NotificationAudience audience,
        Long studentId,
        Long classroomId,
        Long subjectId,
        Long academicPeriodId,
        Long referenceId,
        String title,
        String message,
        NotificationDeliveryStatus deliveryStatus,
        boolean read,
        Instant readAt,
        String readByUserId,
        Instant occurredAt,
        Instant createdAt
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getEventId(),
                n.getEventType(),
                n.getAudience(),
                n.getStudentId(),
                n.getClassroomId(),
                n.getSubjectId(),
                n.getAcademicPeriodId(),
                n.getReferenceId(),
                n.getTitle(),
                n.getMessage(),
                n.getDeliveryStatus(),
                n.isRead(),
                n.getReadAt(),
                n.getReadByUserId(),
                n.getOccurredAt(),
                n.getCreatedAt()
        );
    }
}
