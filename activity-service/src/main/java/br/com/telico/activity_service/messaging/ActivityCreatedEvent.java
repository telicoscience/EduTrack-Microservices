package br.com.telico.activity_service.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import br.com.telico.activity_service.model.Activity;

public record ActivityCreatedEvent(
        String eventId,
        String eventType,
        Instant occurredAt,
        Long activityId,
        String title,
        String type,
        String status,
        Long classroomId,
        Long subjectId,
        Long academicPeriodId,
        BigDecimal maxScore,
        LocalDate dueDate
) {
    public static final String ROUTING_KEY = "activity.created";

    public static ActivityCreatedEvent from(Activity activity) {
        return new ActivityCreatedEvent(
                UUID.randomUUID().toString(),
                ROUTING_KEY,
                Instant.now(),
                activity.getId(),
                activity.getTitle(),
                activity.getType().name(),
                activity.getStatus().name(),
                activity.getClassroomId(),
                activity.getSubjectId(),
                activity.getAcademicPeriodId(),
                activity.getMaxScore(),
                activity.getDueDate()
        );
    }
}