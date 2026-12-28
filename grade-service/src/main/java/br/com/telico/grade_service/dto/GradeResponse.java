package br.com.telico.grade_service.dto;

import java.math.BigDecimal;
import java.time.Instant;

import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;

public record GradeResponse(
        Long id,
        Long studentId,
        Long activityId,
        Long classroomId,
        Long subjectId,
        Long academicPeriodId,
        String activityTitle,
        String activityType,
        BigDecimal activityMaxScore,
        BigDecimal activityWeight,
        BigDecimal score,
        boolean excused,
        GradeStatus status,
        String feedback,
        Long version,
        Instant recordedAt,
        Instant updatedAt
) {
    public static GradeResponse from(Grade grade) {
        return new GradeResponse(
                grade.getId(),
                grade.getStudentId(),
                grade.getActivityId(),
                grade.getClassroomId(),
                grade.getSubjectId(),
                grade.getAcademicPeriodId(),
                grade.getActivityTitle(),
                grade.getActivityType(),
                grade.getActivityMaxScore(),
                grade.getActivityWeight(),
                grade.getScore(),
                grade.isExcused(),
                grade.getStatus(),
                grade.getFeedback(),
                grade.getVersion(),
                grade.getRecordedAt(),
                grade.getUpdatedAt()
        );
    }
}
