package br.com.telico.classroom_service.dto;

import java.time.LocalDate;

import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class AcademicPeriodRequest {

    @NotBlank(message = "code is required")
    @Size(max = 32, message = "code must have at most 32 characters")
    private String code;

    @NotBlank(message = "name is required")
    @Size(max = 120, message = "name must have at most 120 characters")
    private String name;

    @NotNull(message = "schoolYear is required")
    @Min(value = 2000, message = "schoolYear must be >= 2000")
    @Max(value = 2100, message = "schoolYear must be <= 2100")
    private Integer schoolYear;

    @NotNull(message = "periodType is required")
    private AcademicPeriodType periodType;

    @NotNull(message = "startDate is required")
    private LocalDate startDate;

    @NotNull(message = "endDate is required")
    private LocalDate endDate;

    private AcademicPeriodStatus status;

    @Size(max = 64, message = "schoolCode must have at most 64 characters")
    private String schoolCode;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getSchoolYear() {
        return schoolYear;
    }

    public void setSchoolYear(Integer schoolYear) {
        this.schoolYear = schoolYear;
    }

    public AcademicPeriodType getPeriodType() {
        return periodType;
    }

    public void setPeriodType(AcademicPeriodType periodType) {
        this.periodType = periodType;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public AcademicPeriodStatus getStatus() {
        return status;
    }

    public void setStatus(AcademicPeriodStatus status) {
        this.status = status;
    }

    public String getSchoolCode() {
        return schoolCode;
    }

    public void setSchoolCode(String schoolCode) {
        this.schoolCode = schoolCode;
    }
}
