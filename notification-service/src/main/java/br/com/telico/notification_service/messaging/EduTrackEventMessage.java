package br.com.telico.notification_service.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EduTrackEventMessage(
        String eventId,
        String eventType,
        Instant occurredAt,
        // Student event fields
        Long studentId,
        String studentName,
        String registration,
        String grade,
        String classGroup,
        // Activity event fields
        Long activityId,
        String title,
        String type,
        LocalDate dueDate,
        // Grade event fields
        Long gradeId,
        String activityTitle,
        BigDecimal score,
        BigDecimal maxScore,
        // Shared academic scope fields
        Long classroomId,
        Long subjectId,
        Long academicPeriodId,
        String status
) {
}
