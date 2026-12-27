package br.com.telico.grade_service.dto;

import java.math.BigDecimal;

import br.com.telico.grade_service.model.GradeStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class RecordGradeRequest {

    @NotNull(message = "studentId is required")
    @Positive(message = "studentId must be positive")
    private Long studentId;

    @NotNull(message = "activityId is required")
    @Positive(message = "activityId must be positive")
    private Long activityId;

    // Nullable: null represents an explicitly missing/pending grade, distinct from 0.00
    @DecimalMin(value = "0.00", message = "score must be >= 0.00")
    private BigDecimal score;

    private Boolean excused;

    private GradeStatus status;

    @Size(max = 500, message = "feedback must have at most 500 characters")
    private String feedback;

    @Size(max = 300, message = "reason must have at most 300 characters")
    private String reason;

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public BigDecimal getScore() {
        return score;
    }

    public void setScore(BigDecimal score) {
        this.score = score;
    }

    public Boolean getExcused() {
        return excused;
    }

    public void setExcused(Boolean excused) {
        this.excused = excused;
    }

    public GradeStatus getStatus() {
        return status;
    }

    public void setStatus(GradeStatus status) {
        this.status = status;
    }

    public String getFeedback() {
        return feedback;
    }

    public void setFeedback(String feedback) {
        this.feedback = feedback;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
