package br.com.telico.grade_service.client;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface ActivityServiceClient {

    ActivitySummary getActivity(Long activityId);

    record ActivitySummary(
            Long id,
            String title,
            String type,
            String status,
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            BigDecimal maxScore,
            BigDecimal weight,
            LocalDate dueDate
    ) {
    }
}
