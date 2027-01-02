package br.com.telico.grade_service.dto;

import java.math.BigDecimal;
import java.time.Instant;

import br.com.telico.grade_service.model.AverageStrategy;
import br.com.telico.grade_service.model.GradingPolicy;
import br.com.telico.grade_service.model.RecoveryStrategy;
import br.com.telico.grade_service.model.RoundingStrategy;
import br.com.telico.grade_service.model.ScaleMode;

public record GradingPolicyResponse(
        Long id,
        String code,
        String name,
        Long academicPeriodId,
        BigDecimal passingScore,
        BigDecimal maxScore,
        ScaleMode scaleMode,
        AverageStrategy averageStrategy,
        RecoveryStrategy recoveryStrategy,
        Integer roundingScale,
        RoundingStrategy roundingStrategy,
        Boolean missingGradeAsZero,
        Boolean active,
        Integer policyVersion,
        Instant updatedAt
) {
    public static GradingPolicyResponse from(GradingPolicy policy) {
        return new GradingPolicyResponse(
                policy.getId(),
                policy.getCode(),
                policy.getName(),
                policy.getAcademicPeriodId(),
                policy.getPassingScore(),
                policy.getMaxScore(),
                policy.getScaleMode(),
                policy.getAverageStrategy(),
                policy.getRecoveryStrategy(),
                policy.getRoundingScale(),
                policy.getRoundingStrategy(),
                policy.getMissingGradeAsZero(),
                policy.getActive(),
                policy.getPolicyVersion(),
                policy.getUpdatedAt()
        );
    }
}
