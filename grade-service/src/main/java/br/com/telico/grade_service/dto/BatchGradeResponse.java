package br.com.telico.grade_service.dto;

import java.util.List;

public record BatchGradeResponse(
        int totalCount,
        int savedCount,
        int failedCount,
        boolean partialSuccess,
        List<GradeResponse> saved,
        List<FailedItem> failed
) {
    public record FailedItem(
            int index,
            Long gradeId,
            Long studentId,
            Long activityId,
            int status,
            String error,
            String message
    ) {
    }
}
