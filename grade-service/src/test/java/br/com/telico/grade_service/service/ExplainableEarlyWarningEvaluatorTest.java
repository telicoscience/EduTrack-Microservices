package br.com.telico.grade_service.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.service.ExplainableEarlyWarningEvaluator.EarlyWarningAssessment;

class ExplainableEarlyWarningEvaluatorTest {

    private final ExplainableEarlyWarningEvaluator evaluator = new ExplainableEarlyWarningEvaluator();

    @Test
    void ignoresDraftAndExcusedGradesToPreventFalsePositives() {
        Grade draftLow = grade(new BigDecimal("1.00"), GradeStatus.DRAFT, false);
        Grade excusedMissing = grade(null, GradeStatus.PUBLISHED, true);
        Grade publishedGood = grade(new BigDecimal("8.00"), GradeStatus.PUBLISHED, false);

        EarlyWarningAssessment res = evaluator.evaluate(
                10L,
                List.of(draftLow, excusedMissing, publishedGood),
                new BigDecimal("6.00"),
                new BigDecimal("75.00"),
                new BigDecimal("8.50"),
                new BigDecimal("8.00")
        );

        assertThat(res.attentionRecommended()).isFalse();
        assertThat(res.automatedDecisionAllowed()).isFalse();
        assertThat(res.draftGradesIgnored()).isEqualTo(1);
        assertThat(res.excusedGradesIgnored()).isEqualTo(1);
        assertThat(res.factors()).isEmpty();
    }

    @Test
    void emitsExplainableDbGroundedFactorsForAttendanceMissingDeclineAndRecovery() {
        Grade missing1 = grade(null, GradeStatus.PUBLISHED, false);
        Grade missing2 = grade(null, GradeStatus.PUBLISHED, false);
        Grade lowScore = grade(new BigDecimal("4.50"), GradeStatus.PUBLISHED, false);

        EarlyWarningAssessment res = evaluator.evaluate(
                11L,
                List.of(missing1, missing2, lowScore),
                new BigDecimal("6.00"),
                new BigDecimal("74.99"),
                new BigDecimal("7.50"),
                new BigDecimal("4.50")
        );

        assertThat(res.attentionRecommended()).isTrue();
        assertThat(res.automatedDecisionAllowed()).isFalse();
        assertThat(res.factors())
                .extracting(ExplainableEarlyWarningEvaluator.EarlyWarningFactor::code)
                .containsExactlyInAnyOrder(
                        "MISSING_ASSIGNMENTS",
                        "ATTENDANCE_BELOW_75",
                        "DECLINING_TREND",
                        "RECOVERY_TRIGGER"
                );
        assertThat(res.factors()).allSatisfy(f -> assertThat(f.evidenceSource()).isNotBlank());
    }

    private Grade grade(BigDecimal score, GradeStatus status, boolean excused) {
        Grade g = new Grade();
        g.setScore(score);
        g.setStatus(status);
        g.setExcused(excused);
        return g;
    }
}
