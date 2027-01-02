package br.com.telico.grade_service.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;

/**
 * Pure deterministic, 100%-DB-grounded explainable early-warning evaluator (Sprint 35 — #127).
 * Produces concrete, verifiable factor breakdowns strictly from published records:
 * - Excludes unpublished DRAFT grades to prevent false-positive labeling from incomplete data.
 * - Excludes excused evaluations (excused=true) from missing-work alerts.
 * - Never emits opaque black-box scores or automated retention/failure decisions.
 */
@Component
public class ExplainableEarlyWarningEvaluator {

    public static final BigDecimal DEFAULT_ATTENDANCE_THRESHOLD = new BigDecimal("75.00");
    public static final BigDecimal DECLINING_DROP_THRESHOLD = new BigDecimal("1.50");

    public record EarlyWarningFactor(
            String code,
            String severity,
            String explanation,
            String evidenceSource
    ) {}

    public record EarlyWarningAssessment(
            Long studentId,
            boolean attentionRecommended,
            boolean automatedDecisionAllowed,
            int publishedGradesEvaluated,
            int draftGradesIgnored,
            int excusedGradesIgnored,
            List<EarlyWarningFactor> factors
    ) {}

    public EarlyWarningAssessment evaluate(
            Long studentId,
            List<Grade> grades,
            BigDecimal passingScore,
            BigDecimal attendancePercentage,
            BigDecimal priorPeriodAverage,
            BigDecimal currentPeriodAverage
    ) {
        BigDecimal effectivePassing = passingScore != null ? passingScore : new BigDecimal("6.00");
        List<EarlyWarningFactor> factors = new ArrayList<>();

        int publishedEvaluated = 0;
        int draftsIgnored = 0;
        int excusedIgnored = 0;
        int missingUnexcused = 0;
        BigDecimal scoreSum = BigDecimal.ZERO;
        int numericCount = 0;

        if (grades != null) {
            for (Grade g : grades) {
                if (g.getStatus() != GradeStatus.PUBLISHED) {
                    draftsIgnored++;
                    continue;
                }
                if (g.isExcused()) {
                    excusedIgnored++;
                    continue;
                }
                publishedEvaluated++;
                if (g.getScore() == null) {
                    missingUnexcused++;
                } else {
                    scoreSum = scoreSum.add(g.getScore());
                    numericCount++;
                }
            }
        }

        if (missingUnexcused >= 2) {
            factors.add(new EarlyWarningFactor(
                    "MISSING_ASSIGNMENTS",
                    "WARNING",
                    missingUnexcused + " published non-excused evaluation(s) have no recorded score",
                    "grade_db.grades(status=PUBLISHED, excused=false, score IS NULL)"
            ));
        }

        if (attendancePercentage != null && attendancePercentage.compareTo(DEFAULT_ATTENDANCE_THRESHOLD) < 0) {
            factors.add(new EarlyWarningFactor(
                    "ATTENDANCE_BELOW_75",
                    "HIGH",
                    "Attendance rate " + attendancePercentage.setScale(2, RoundingMode.HALF_UP)
                            + "% is below statutory 75.00% threshold",
                    "classroom_db.attendance_sessions"
            ));
        }

        if (priorPeriodAverage != null && currentPeriodAverage != null) {
            BigDecimal drop = priorPeriodAverage.subtract(currentPeriodAverage);
            if (drop.compareTo(DECLINING_DROP_THRESHOLD) >= 0) {
                factors.add(new EarlyWarningFactor(
                        "DECLINING_TREND",
                        "WARNING",
                        "Average dropped by " + drop.setScale(2, RoundingMode.HALF_UP)
                                + " points (" + priorPeriodAverage + " -> " + currentPeriodAverage + ")",
                        "grade_db.grades(period comparison)"
                ));
            }
        }

        if (numericCount > 0) {
            BigDecimal avg = scoreSum.divide(BigDecimal.valueOf(numericCount), 2, RoundingMode.HALF_UP);
            if (avg.compareTo(effectivePassing) < 0) {
                factors.add(new EarlyWarningFactor(
                        "RECOVERY_TRIGGER",
                        "HIGH",
                        "Published numeric average " + avg + " is below passing score " + effectivePassing,
                        "grade_db.grades + grading_policies"
                ));
            }
        }

        return new EarlyWarningAssessment(
                studentId,
                !factors.isEmpty(),
                false,
                publishedEvaluated,
                draftsIgnored,
                excusedIgnored,
                List.copyOf(factors)
        );
    }
}
