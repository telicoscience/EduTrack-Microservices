package br.com.telico.classroom_service.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class CreateEnrollmentRequest {

    @NotNull(message = "studentId is required")
    @Positive(message = "studentId must be positive")
    private Long studentId;

    @NotNull(message = "classroomId is required")
    @Positive(message = "classroomId must be positive")
    private Long classroomId;

    @NotNull(message = "academicPeriodId is required")
    @Positive(message = "academicPeriodId must be positive")
    private Long academicPeriodId;

    private LocalDate enrollmentDate;

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public Long getClassroomId() {
        return classroomId;
    }

    public void setClassroomId(Long classroomId) {
        this.classroomId = classroomId;
    }

    public Long getAcademicPeriodId() {
        return academicPeriodId;
    }

    public void setAcademicPeriodId(Long academicPeriodId) {
        this.academicPeriodId = academicPeriodId;
    }

    public LocalDate getEnrollmentDate() {
        return enrollmentDate;
    }

    public void setEnrollmentDate(LocalDate enrollmentDate) {
        this.enrollmentDate = enrollmentDate;
    }
}
