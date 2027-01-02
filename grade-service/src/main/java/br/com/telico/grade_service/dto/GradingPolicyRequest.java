package br.com.telico.grade_service.dto;

import java.math.BigDecimal;

import br.com.telico.grade_service.model.AverageStrategy;
import br.com.telico.grade_service.model.RecoveryStrategy;
import br.com.telico.grade_service.model.RoundingStrategy;
import br.com.telico.grade_service.model.ScaleMode;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class GradingPolicyRequest {

    @NotBlank(message = "code is required")
    @Size(max = 64, message = "code must have at most 64 characters")
    private String code;

    @NotBlank(message = "name is required")
    @Size(max = 150, message = "name must have at most 150 characters")
    private String name;

    @Positive(message = "academicPeriodId must be positive")
    private Long academicPeriodId;

    @NotNull(message = "passingScore is required")
    @DecimalMin(value = "0.00", message = "passingScore must be >= 0.00")
    @DecimalMax(value = "1000.00", message = "passingScore must be <= 1000.00")
    private BigDecimal passingScore;

    @DecimalMin(value = "1.00", message = "maxScore must be >= 1.00")
    @DecimalMax(value = "1000.00", message = "maxScore must be <= 1000.00")
    private BigDecimal maxScore;

    private ScaleMode scaleMode;

    @NotNull(message = "averageStrategy is required")
    private AverageStrategy averageStrategy;

    @NotNull(message = "recoveryStrategy is required")
    private RecoveryStrategy recoveryStrategy;

    @NotNull(message = "roundingScale is required")
    @Min(value = 0, message = "roundingScale must be >= 0")
    @Max(value = 4, message = "roundingScale must be <= 4")
    private Integer roundingScale;

    @NotNull(message = "roundingStrategy is required")
    private RoundingStrategy roundingStrategy;

    private Boolean missingGradeAsZero;

    private Boolean active;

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

    public Long getAcademicPeriodId() {
        return academicPeriodId;
    }

    public void setAcademicPeriodId(Long academicPeriodId) {
        this.academicPeriodId = academicPeriodId;
    }

    public BigDecimal getPassingScore() {
        return passingScore;
    }

    public void setPassingScore(BigDecimal passingScore) {
        this.passingScore = passingScore;
    }

    public BigDecimal getMaxScore() {
        return maxScore;
    }

    public void setMaxScore(BigDecimal maxScore) {
        this.maxScore = maxScore;
    }

    public ScaleMode getScaleMode() {
        return scaleMode;
    }

    public void setScaleMode(ScaleMode scaleMode) {
        this.scaleMode = scaleMode;
    }

    public AverageStrategy getAverageStrategy() {
        return averageStrategy;
    }

    public void setAverageStrategy(AverageStrategy averageStrategy) {
        this.averageStrategy = averageStrategy;
    }

    public RecoveryStrategy getRecoveryStrategy() {
        return recoveryStrategy;
    }

    public void setRecoveryStrategy(RecoveryStrategy recoveryStrategy) {
        this.recoveryStrategy = recoveryStrategy;
    }

    public Integer getRoundingScale() {
        return roundingScale;
    }

    public void setRoundingScale(Integer roundingScale) {
        this.roundingScale = roundingScale;
    }

    public RoundingStrategy getRoundingStrategy() {
        return roundingStrategy;
    }

    public void setRoundingStrategy(RoundingStrategy roundingStrategy) {
        this.roundingStrategy = roundingStrategy;
    }

    public Boolean getMissingGradeAsZero() {
        return missingGradeAsZero;
    }

    public void setMissingGradeAsZero(Boolean missingGradeAsZero) {
        this.missingGradeAsZero = missingGradeAsZero;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }
}
