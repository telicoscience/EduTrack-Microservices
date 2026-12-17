package br.com.telico.classroom_service.model;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "academic_periods")
public class AcademicPeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false)
    private Integer schoolYear;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AcademicPeriodType periodType;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AcademicPeriodStatus status = AcademicPeriodStatus.PLANNED;

    @Column(length = 64)
    private String schoolCode;

    public AcademicPeriod() {
    }

    public AcademicPeriod(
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
        this.id = id;
        this.code = code;
        this.name = name;
        this.schoolYear = schoolYear;
        this.periodType = periodType;
        this.startDate = startDate;
        this.endDate = endDate;
        this.status = status != null ? status : AcademicPeriodStatus.PLANNED;
        this.schoolCode = schoolCode;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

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
