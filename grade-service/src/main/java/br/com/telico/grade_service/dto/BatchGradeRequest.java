package br.com.telico.grade_service.dto;

import java.math.BigDecimal;
import java.util.List;

import br.com.telico.grade_service.model.GradeStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class BatchGradeRequest {

    @NotEmpty(message = "items must not be empty")
    @Size(max = 200, message = "batch supports at most 200 items per request")
    @Valid
    private List<BatchGradeItem> items;

    public List<BatchGradeItem> getItems() {
        return items;
    }

    public void setItems(List<BatchGradeItem> items) {
        this.items = items;
    }

    public static class BatchGradeItem {

        private Long gradeId;

        @NotNull(message = "studentId is required")
        @Positive(message = "studentId must be positive")
        private Long studentId;

        @NotNull(message = "activityId is required")
        @Positive(message = "activityId must be positive")
        private Long activityId;

        @DecimalMin(value = "0.00", message = "score must be >= 0.00")
        private BigDecimal score;

        private Boolean excused;

        private GradeStatus status;

        @Size(max = 500, message = "feedback must have at most 500 characters")
        private String feedback;

        @Size(max = 300, message = "reason must have at most 300 characters")
        private String reason;

        private Long expectedVersion;

        @Size(max = 128, message = "idempotencyKey must have at most 128 characters")
        private String idempotencyKey;

        public Long getGradeId() {
            return gradeId;
        }

        public void setGradeId(Long gradeId) {
            this.gradeId = gradeId;
        }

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

        public Long getExpectedVersion() {
            return expectedVersion;
        }

        public void setExpectedVersion(Long expectedVersion) {
            this.expectedVersion = expectedVersion;
        }

        public String getIdempotencyKey() {
            return idempotencyKey;
        }

        public void setIdempotencyKey(String idempotencyKey) {
            this.idempotencyKey = idempotencyKey;
        }
    }
}
