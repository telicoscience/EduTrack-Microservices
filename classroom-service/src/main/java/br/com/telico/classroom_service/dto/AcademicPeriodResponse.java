package br.com.telico.classroom_service.dto;

import java.time.LocalDate;

import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;

public record AcademicPeriodResponse(
        Long id,
        String code,
        String name,
        Integer schoolYear,
        AcademicPeriodType periodType,
        LocalDate startDate,
        LocalDate endDate,
        AcademicPeriodStatus status,
        String schoolCode
) {
    public static AcademicPeriodResponse from(AcademicPeriod period) {
        return new AcademicPeriodResponse(
                period.getId(),
                period.getCode(),
                period.getName(),
                period.getSchoolYear(),
                period.getPeriodType(),
                period.getStartDate(),
                period.getEndDate(),
                period.getStatus(),
                period.getSchoolCode()
        );
    }
}
