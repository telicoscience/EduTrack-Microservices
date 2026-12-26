package br.com.telico.grade_service.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import br.com.telico.grade_service.model.Grade;

public record GradeEvent(
        String eventId,
        String eventType,
        Instant occurredAt,
        Long gradeId,
        Long studentId,
        Long activityId,
        String activityTitle,
        Long classroomId,
        Long subjectId,
        Long academicPeriodId,
        BigDecimal score,
        BigDecimal maxScore,
        String status
) {
    public static final String CREATED_ROUTING_KEY = "grade.created";
    public static final String PUBLISHED_ROUTING_KEY = "grade.published";

    public static GradeEvent created(Grade grade) {
        return from(CREATED_ROUTING_KEY, grade);
    }

    public static GradeEvent published(Grade grade) {
        return from(PUBLISHED_ROUTING_KEY, grade);
    }

    private static GradeEvent from(String eventType, Grade grade) {
        return new GradeEvent(
                UUID.randomUUID().toString(),
                eventType,
                Instant.now(),
                grade.getId(),
                grade.getStudentId(),
                grade.getActivityId(),
                grade.getActivityTitle(),
                grade.getClassroomId(),
                grade.getSubjectId(),
                grade.getAcademicPeriodId(),
                grade.getScore(),
                grade.getActivityMaxScore(),
                grade.getStatus().name()
        );
    }
}