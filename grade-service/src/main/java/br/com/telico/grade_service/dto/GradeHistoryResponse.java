package br.com.telico.grade_service.dto;

import java.math.BigDecimal;
import java.time.Instant;

import br.com.telico.grade_service.model.GradeHistory;
import br.com.telico.grade_service.model.GradeStatus;

public record GradeHistoryResponse(
        Long id,
        Long gradeId,
        Long studentId,
        Long activityId,
        BigDecimal previousScore,
        BigDecimal newScore,
        GradeStatus previousStatus,
        GradeStatus newStatus,
        String changeReason,
        String actorUserId,
        String actorEmail,
        String actorRole,
        Instant changedAt
) {
    public static GradeHistoryResponse from(GradeHistory history) {
        return new GradeHistoryResponse(
                history.getId(),
                history.getGradeId(),
                history.getStudentId(),
                history.getActivityId(),
                history.getPreviousScore(),
                history.getNewScore(),
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getChangeReason(),
                history.getActorUserId(),
                history.getActorEmail(),
                history.getActorRole(),
                history.getChangedAt()
        );
    }
}
