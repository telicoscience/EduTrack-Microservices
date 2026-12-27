package br.com.telico.grade_service.dto;

import java.math.BigDecimal;

import br.com.telico.grade_service.model.GradeStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

public class UpdateGradeRequest {

    @DecimalMin(value = "0.00", message = "score must be >= 0.00")
    private BigDecimal score;

    private Boolean excused;

    private GradeStatus status;

    @Size(max = 500, message = "feedback must have at most 500 characters")
    private String feedback;

    @Size(max = 300, message = "reason must have at most 300 characters")
    private String reason;

    // Optional optimistic lock check for stale update detection (S17 alignment)
    private Long expectedVersion;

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

    public Long getExpectedVersion() {
        return expectedVersion;
    }

    public void setExpectedVersion(Long expectedVersion) {
        this.expectedVersion = expectedVersion;
    }
}
