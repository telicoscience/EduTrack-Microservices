package br.com.telico.activity_service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import br.com.telico.activity_service.model.Activity;
import br.com.telico.activity_service.model.ActivityStatus;
import br.com.telico.activity_service.model.ActivityType;

public record ActivityResponse(
        Long id,
        String title,
        String description,
        ActivityType type,
        ActivityStatus status,
        Long classroomId,
        Long subjectId,
        Long academicPeriodId,
        Long teachingAssignmentId,
        BigDecimal maxScore,
        BigDecimal weight,
        LocalDate dueDate,
        LocalTime dueTime,
        Instant createdAt,
        Instant updatedAt
) {
    public static ActivityResponse from(Activity activity) {
        return new ActivityResponse(
                activity.getId(),
                activity.getTitle(),
                activity.getDescription(),
                activity.getType(),
                activity.getStatus(),
                activity.getClassroomId(),
                activity.getSubjectId(),
                activity.getAcademicPeriodId(),
                activity.getTeachingAssignmentId(),
                activity.getMaxScore(),
                activity.getWeight(),
                activity.getDueDate(),
                activity.getDueTime(),
                activity.getCreatedAt(),
                activity.getUpdatedAt()
        );
    }
}
