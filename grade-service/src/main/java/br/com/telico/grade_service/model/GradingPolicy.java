package br.com.telico.grade_service.model;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "grading_policies")
public class GradingPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "academic_period_id")
    private Long academicPeriodId;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal passingScore;

    @Column(name = "max_score", nullable = false, precision = 6, scale = 2)
    private BigDecimal maxScore = new BigDecimal("10.00");

    @Enumerated(EnumType.STRING)
    @Column(name = "scale_mode", nullable = false, length = 20)
    private ScaleMode scaleMode = ScaleMode.POINTS;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AverageStrategy averageStrategy = AverageStrategy.WEIGHTED_AVERAGE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RecoveryStrategy recoveryStrategy = RecoveryStrategy.REPLACE_IF_HIGHER;

    @Column(nullable = false)
    private Integer roundingScale = 2;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoundingStrategy roundingStrategy = RoundingStrategy.HALF_UP;

    @Column(nullable = false)
    private Boolean missingGradeAsZero = false;

    @Column(nullable = false)
    private Boolean active = true;

    @Column(name = "active_scope_key", unique = true, length = 64)
    private String activeScopeKey;

    @Column(nullable = false)
    private Integer policyVersion = 1;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public static String buildActiveScopeKey(Long academicPeriodId) {
        return academicPeriodId == null ? "DEFAULT" : "PERIOD:" + academicPeriodId;
    }

    public GradingPolicy() {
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
        return maxScore != null ? maxScore : new BigDecimal("10.00");
    }

    public void setMaxScore(BigDecimal maxScore) {
        this.maxScore = maxScore != null ? maxScore : new BigDecimal("10.00");
    }

    public ScaleMode getScaleMode() {
        return scaleMode != null ? scaleMode : ScaleMode.POINTS;
    }

    public void setScaleMode(ScaleMode scaleMode) {
        this.scaleMode = scaleMode != null ? scaleMode : ScaleMode.POINTS;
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

    public String getActiveScopeKey() {
        return activeScopeKey;
    }

    public void setActiveScopeKey(String activeScopeKey) {
        this.activeScopeKey = activeScopeKey;
    }

    public Integer getPolicyVersion() {
        return policyVersion;
    }

    public void setPolicyVersion(Integer policyVersion) {
        this.policyVersion = policyVersion;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
