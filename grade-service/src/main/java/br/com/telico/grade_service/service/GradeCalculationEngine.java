package br.com.telico.grade_service.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Component;

import br.com.telico.grade_service.dto.GradeResponse;
import br.com.telico.grade_service.dto.ReportCardResponse.PolicyAppliedSummary;
import br.com.telico.grade_service.dto.ReportCardResponse.SubjectReportEntry;
import br.com.telico.grade_service.model.AverageStrategy;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.model.GradingPolicy;
import br.com.telico.grade_service.model.RecoveryStrategy;
import br.com.telico.grade_service.model.ScaleMode;

@Component
public class GradeCalculationEngine {

    private static final BigDecimal TWO = new BigDecimal("2");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int INTERMEDIATE_SCALE = 10;

    public SubjectReportEntry calculateSubjectReport(
            Long academicPeriodId,
            Long subjectId,
            Long classroomId,
            List<Grade> grades,
            GradingPolicy policy
    ) {
        int scale = policy.getRoundingScale();
        RoundingMode roundingMode = policy.getRoundingStrategy().toRoundingMode();

        int gradedCount = 0;
        int missingCount = 0;
        int zeroCount = 0;
        int draftCount = 0;

        BigDecimal weightedScoreSum = BigDecimal.ZERO;
        BigDecimal weightSum = BigDecimal.ZERO;
        BigDecimal arithmeticSum = BigDecimal.ZERO;
        int regularEffectiveCount = 0;

        BigDecimal highestRecovery = null;

        for (Grade grade : grades) {
            if (grade.getStatus() == GradeStatus.DRAFT) {
                draftCount++;
            }

            if (grade.isExcused()) {
                // Excused assessment: neither penalized as zero nor counted as missing/ungraded
                continue;
            }

            BigDecimal score = grade.getScore();
            if (score == null) {
                missingCount++;
            } else {
                gradedCount++;
                if (score.compareTo(BigDecimal.ZERO) == 0) {
                    zeroCount++;
                }
            }

            boolean isRecovery = "RECOVERY".equalsIgnoreCase(grade.getActivityType());
            if (isRecovery) {
                if (score != null) {
                    BigDecimal normalizedRecovery = normalizeScoreForPolicy(grade, policy, score, roundingMode);
                    if (highestRecovery == null || normalizedRecovery.compareTo(highestRecovery) > 0) {
                        highestRecovery = normalizedRecovery;
                    }
                }
            } else {
                BigDecimal effectiveScore = score;
                if (effectiveScore == null && Boolean.TRUE.equals(policy.getMissingGradeAsZero())) {
                    effectiveScore = BigDecimal.ZERO;
                }
                if (effectiveScore != null) {
                    BigDecimal normalizedScore = normalizeScoreForPolicy(grade, policy, effectiveScore, roundingMode);
                    BigDecimal weight = grade.getActivityWeight() != null && grade.getActivityWeight().compareTo(BigDecimal.ZERO) > 0
                            ? grade.getActivityWeight()
                            : BigDecimal.ONE;
                    weightedScoreSum = weightedScoreSum.add(normalizedScore.multiply(weight));
                    weightSum = weightSum.add(weight);
                    arithmeticSum = arithmeticSum.add(normalizedScore);
                    regularEffectiveCount++;
                }
            }
        }

        BigDecimal regularAverage = null;
        if (regularEffectiveCount > 0) {
            if (policy.getAverageStrategy() == AverageStrategy.ARITHMETIC_AVERAGE) {
                regularAverage = arithmeticSum
                        .divide(BigDecimal.valueOf(regularEffectiveCount), INTERMEDIATE_SCALE, roundingMode)
                        .setScale(scale, roundingMode);
            } else {
                regularAverage = weightedScoreSum
                        .divide(weightSum, INTERMEDIATE_SCALE, roundingMode)
                        .setScale(scale, roundingMode);
            }
        }

        BigDecimal roundedRecovery = highestRecovery != null
                ? highestRecovery.setScale(scale, roundingMode)
                : null;

        BigDecimal finalAverage = computeFinalAverage(regularAverage, roundedRecovery, policy, scale, roundingMode);

        String publicationStatus = (draftCount == 0 && missingCount == 0 && gradedCount > 0)
                ? "FINAL"
                : "PROVISIONAL";

        String academicResult;
        if (finalAverage == null) {
            academicResult = "PENDING";
        } else if (finalAverage.compareTo(policy.getPassingScore()) >= 0) {
            academicResult = "APPROVED";
        } else if (roundedRecovery == null) {
            academicResult = "RECOVERY_REQUIRED";
        } else {
            academicResult = "FAILED";
        }

        PolicyAppliedSummary policySummary = new PolicyAppliedSummary(
                policy.getCode(),
                policy.getName(),
                policy.getPolicyVersion(),
                policy.getPassingScore(),
                policy.getMaxScore(),
                policy.getScaleMode().name(),
                policy.getAverageStrategy().name(),
                policy.getRecoveryStrategy().name(),
                policy.getRoundingScale(),
                policy.getRoundingStrategy().name(),
                policy.getMissingGradeAsZero()
        );

        return new SubjectReportEntry(
                academicPeriodId,
                subjectId,
                classroomId,
                regularAverage,
                roundedRecovery,
                finalAverage,
                gradedCount,
                missingCount,
                zeroCount,
                draftCount,
                publicationStatus,
                academicResult,
                policySummary,
                grades.stream().map(GradeResponse::from).toList()
        );
    }

    private BigDecimal normalizeScoreForPolicy(
            Grade grade,
            GradingPolicy policy,
            BigDecimal rawScore,
            RoundingMode roundingMode
    ) {
        if (policy.getScaleMode() != ScaleMode.PERCENTAGE) {
            return rawScore;
        }
        BigDecimal denominator = grade.getActivityMaxScore() != null
                && grade.getActivityMaxScore().compareTo(BigDecimal.ZERO) > 0
                ? grade.getActivityMaxScore()
                : policy.getMaxScore();
        if (denominator == null || denominator.compareTo(BigDecimal.ZERO) <= 0) {
            denominator = HUNDRED;
        }
        return rawScore.multiply(HUNDRED).divide(denominator, INTERMEDIATE_SCALE, roundingMode);
    }

    private BigDecimal computeFinalAverage(
            BigDecimal regularAverage,
            BigDecimal recoveryScore,
            GradingPolicy policy,
            int scale,
            RoundingMode roundingMode
    ) {
        if (recoveryScore == null) {
            return regularAverage;
        }
        if (regularAverage == null) {
            return recoveryScore.setScale(scale, roundingMode);
        }
        RecoveryStrategy strategy = policy.getRecoveryStrategy();
        if (strategy == RecoveryStrategy.AVERAGE_WITH_REGULAR) {
            return regularAverage.add(recoveryScore)
                    .divide(TWO, INTERMEDIATE_SCALE, roundingMode)
                    .setScale(scale, roundingMode);
        }
        // REPLACE_IF_HIGHER and HIGHEST_SCORE both keep the higher value without lowering the regular average
        return regularAverage.max(recoveryScore).setScale(scale, roundingMode);
    }
}
