package br.com.telico.grade_service.dto;

import java.math.BigDecimal;

public record StudentAverageResponse(
        Long studentId,
        Long academicPeriodId,
        Long subjectId,
        boolean publishedOnly,
        BigDecimal average,
        int gradedCount,
        int missingCount,
        int zeroCount,
        String publicationStatus
) {
}
