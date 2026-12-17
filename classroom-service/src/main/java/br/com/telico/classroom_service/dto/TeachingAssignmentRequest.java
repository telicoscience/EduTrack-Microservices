package br.com.telico.classroom_service.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class TeachingAssignmentRequest {

    @NotNull(message = "teacherId is required")
    @Positive(message = "teacherId must be positive")
    private Long teacherId;

    @NotNull(message = "classroomId is required")
    @Positive(message = "classroomId must be positive")
    private Long classroomId;

    @NotNull(message = "subjectId is required")
    @Positive(message = "subjectId must be positive")
    private Long subjectId;

    @NotNull(message = "academicPeriodId is required")
    @Positive(message = "academicPeriodId must be positive")
    private Long academicPeriodId;

    @Positive(message = "weeklyHours must be positive")
    private Integer weeklyHours;

    private LocalDate startDate;

    private LocalDate endDate;

    public Long getTeacherId() {
        return teacherId;
    }

    public void setTeacherId(Long teacherId) {
        this.teacherId = teacherId;
    }

    public Long getClassroomId() {
        return classroomId;
    }

    public void setClassroomId(Long classroomId) {
        this.classroomId = classroomId;
    }

    public Long getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Long subjectId) {
        this.subjectId = subjectId;
    }

    public Long getAcademicPeriodId() {
        return academicPeriodId;
    }

    public void setAcademicPeriodId(Long academicPeriodId) {
        this.academicPeriodId = academicPeriodId;
    }

    public Integer getWeeklyHours() {
        return weeklyHours;
    }

    public void setWeeklyHours(Integer weeklyHours) {
        this.weeklyHours = weeklyHours;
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
}
