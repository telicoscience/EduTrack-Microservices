package br.com.telico.activity_service.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import br.com.telico.activity_service.model.ActivityStatus;
import br.com.telico.activity_service.model.ActivityType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class ActivityRequest {

    @NotBlank(message = "title is required")
    @Size(max = 150, message = "title must have at most 150 characters")
    private String title;

    @Size(max = 1000, message = "description must have at most 1000 characters")
    private String description;

    @NotNull(message = "type is required")
    private ActivityType type;

    private ActivityStatus status;

    @NotNull(message = "classroomId is required")
    @Positive(message = "classroomId must be positive")
    private Long classroomId;

    @NotNull(message = "subjectId is required")
    @Positive(message = "subjectId must be positive")
    private Long subjectId;

    @NotNull(message = "academicPeriodId is required")
    @Positive(message = "academicPeriodId must be positive")
    private Long academicPeriodId;

    @Positive(message = "teachingAssignmentId must be positive")
    private Long teachingAssignmentId;

    @NotNull(message = "maxScore is required")
    @DecimalMin(value = "0.01", message = "maxScore must be at least 0.01")
    @DecimalMax(value = "1000.00", message = "maxScore must be at most 1000.00")
    private BigDecimal maxScore;

    @DecimalMin(value = "0.01", message = "weight must be at least 0.01")
    @DecimalMax(value = "100.00", message = "weight must be at most 100.00")
    private BigDecimal weight;

    @NotNull(message = "dueDate is required")
    private LocalDate dueDate;

    private LocalTime dueTime;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public ActivityType getType() {
        return type;
    }

    public void setType(ActivityType type) {
        this.type = type;
    }

    public ActivityStatus getStatus() {
        return status;
    }

    public void setStatus(ActivityStatus status) {
        this.status = status;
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

    public Long getTeachingAssignmentId() {
        return teachingAssignmentId;
    }

    public void setTeachingAssignmentId(Long teachingAssignmentId) {
        this.teachingAssignmentId = teachingAssignmentId;
    }

    public BigDecimal getMaxScore() {
        return maxScore;
    }

    public void setMaxScore(BigDecimal maxScore) {
        this.maxScore = maxScore;
    }

    public BigDecimal getWeight() {
        return weight;
    }

    public void setWeight(BigDecimal weight) {
        this.weight = weight;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public LocalTime getDueTime() {
        return dueTime;
    }

    public void setDueTime(LocalTime dueTime) {
        this.dueTime = dueTime;
    }
}
