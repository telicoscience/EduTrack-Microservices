package br.com.telico.grade_service.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import br.com.telico.grade_service.dto.AnalyticsDtos.AnalyticsOverviewResponse;
import br.com.telico.grade_service.dto.AnalyticsDtos.DataQualityReport;
import br.com.telico.grade_service.dto.AnalyticsDtos.PerformanceBands;
import br.com.telico.grade_service.dto.AnalyticsDtos.PeriodTrendMetric;
import br.com.telico.grade_service.dto.AnalyticsDtos.StudentProgressTrendResponse;
import br.com.telico.grade_service.dto.AnalyticsDtos.SubjectPerformanceMetric;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.model.GradingPolicy;

@Component
public class LearningAnalyticsEngine {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal STABLE_DELTA_THRESHOLD = new BigDecimal("0.20");
    private static final int SMALL_SAMPLE_LIMIT = 5;

    public AnalyticsOverviewResponse buildOverview(
            String viewerRole,
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            boolean publishedOnly,
            List<Grade> grades,
            GradingPolicy policy
    ) {
        BigDecimal passingThreshold = policy.getPassingScore();
        BigDecimal recoveryThreshold = passingThreshold.subtract(new BigDecimal("2.00")).max(BigDecimal.ZERO);
        int scale = policy.getRoundingScale();
        RoundingMode rounding = policy.getRoundingStrategy().toRoundingMode();

        List<BigDecimal> nonNullScores = extractSortedScores(grades);
        int gradedCount = nonNullScores.size();
        int missingCount = grades.size() - gradedCount;
        int zeroCount = countZeros(nonNullScores);

        Set<Long> students = grades.stream().map(Grade::getStudentId).collect(Collectors.toSet());
        Set<Long> classrooms = grades.stream().map(Grade::getClassroomId).collect(Collectors.toSet());
        Set<Long> subjects = grades.stream().map(Grade::getSubjectId).collect(Collectors.toSet());

        BigDecimal mean = computeMean(nonNullScores, scale, rounding);
        BigDecimal median = computeMedian(nonNullScores, scale, rounding);
        BigDecimal min = nonNullScores.isEmpty() ? null : nonNullScores.get(0);
        BigDecimal max = nonNullScores.isEmpty() ? null : nonNullScores.get(nonNullScores.size() - 1);

        PerformanceBands bands = computeBands(nonNullScores, passingThreshold, recoveryThreshold);
        List<PeriodTrendMetric> periodTrends = computePeriodTrends(grades, passingThreshold, scale, rounding);
        List<SubjectPerformanceMetric> subjectBreakdown = computeSubjectBreakdown(grades, passingThreshold, scale, rounding);
        DataQualityReport dataQuality = buildDataQualityReport(grades);

        return new AnalyticsOverviewResponse(
                viewerRole,
                classroomId,
                subjectId,
                academicPeriodId,
                publishedOnly,
                passingThreshold,
                recoveryThreshold,
                grades.size(),
                gradedCount,
                missingCount,
                zeroCount,
                students.size(),
                classrooms.size(),
                subjects.size(),
                mean,
                median,
                min,
                max,
                bands,
                periodTrends,
                subjectBreakdown,
                dataQuality
        );
    }

    public StudentProgressTrendResponse buildStudentTrends(
            Long studentId,
            Long subjectId,
            boolean publishedOnly,
            List<Grade> grades,
            GradingPolicy policy
    ) {
        BigDecimal passingThreshold = policy.getPassingScore();
        int scale = policy.getRoundingScale();
        RoundingMode rounding = policy.getRoundingStrategy().toRoundingMode();

        List<BigDecimal> nonNullScores = extractSortedScores(grades);
        BigDecimal mean = computeMean(nonNullScores, scale, rounding);
        BigDecimal median = computeMedian(nonNullScores, scale, rounding);
        List<PeriodTrendMetric> periodTrends = computePeriodTrends(grades, passingThreshold, scale, rounding);
        List<SubjectPerformanceMetric> subjectBreakdown = computeSubjectBreakdown(grades, passingThreshold, scale, rounding);
        DataQualityReport dataQuality = buildDataQualityReport(grades);

        String overallDirection = resolveOverallTrend(periodTrends);

        return new StudentProgressTrendResponse(
                studentId,
                subjectId,
                publishedOnly,
                passingThreshold,
                mean,
                median,
                overallDirection,
                periodTrends,
                subjectBreakdown,
                dataQuality
        );
    }

    public DataQualityReport buildDataQualityReport(List<Grade> grades) {
        int total = grades.size();
        int graded = 0;
        int missing = 0;
        int zeros = 0;
        int published = 0;
        int drafts = 0;

        for (Grade g : grades) {
            if (g.getScore() == null) {
                missing++;
            } else {
                graded++;
                if (g.getScore().compareTo(BigDecimal.ZERO) == 0) {
                    zeros++;
                }
            }
            if (g.getStatus() == GradeStatus.PUBLISHED) {
                published++;
            } else {
                drafts++;
            }
        }

        BigDecimal completeness = percentage(graded, total);
        BigDecimal publicationRate = percentage(published, total);
        boolean smallSample = graded < SMALL_SAMPLE_LIMIT;

        List<String> warnings = new ArrayList<>();
        if (total == 0) {
            warnings.add("No grade records found for the selected filters.");
        } else {
            if (missing > 0) {
                warnings.add(missing + " grade record(s) have missing scores (null) and are excluded from averages.");
            }
            if (drafts > 0) {
                warnings.add(drafts + " grade record(s) remain in DRAFT status and are not yet visible to students or guardians.");
            }
            if (zeros > 0) {
                warnings.add(zeros + " grade record(s) have an explicit score of 0.00 (counted distinctly from missing entries).");
            }
            if (smallSample) {
                warnings.add("Small sample size (" + graded + " graded entries): interpret averages and rates cautiously.");
            }
        }

        String qualityStatus;
        if (graded == 0) {
            qualityStatus = "INSUFFICIENT_DATA";
        } else if (missing > 0 || drafts > 0 || smallSample) {
            qualityStatus = "NEEDS_ATTENTION";
        } else {
            qualityStatus = "GOOD";
        }

        return new DataQualityReport(
                total,
                graded,
                missing,
                zeros,
                published,
                drafts,
                completeness,
                publicationRate,
                smallSample,
                qualityStatus,
                warnings
        );
    }

    private List<BigDecimal> extractSortedScores(List<Grade> grades) {
        List<BigDecimal> scores = new ArrayList<>();
        for (Grade g : grades) {
            if (g.getScore() != null) {
                scores.add(g.getScore());
            }
        }
        Collections.sort(scores);
        return scores;
    }

    private int countZeros(List<BigDecimal> scores) {
        int zeros = 0;
        for (BigDecimal s : scores) {
            if (s.compareTo(BigDecimal.ZERO) == 0) {
                zeros++;
            }
        }
        return zeros;
    }

    private BigDecimal computeMean(List<BigDecimal> scores, int scale, RoundingMode rounding) {
        if (scores.isEmpty()) {
            return null;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal s : scores) {
            sum = sum.add(s);
        }
        return sum.divide(BigDecimal.valueOf(scores.size()), scale, rounding);
    }

    private BigDecimal computeMedian(List<BigDecimal> sortedScores, int scale, RoundingMode rounding) {
        if (sortedScores.isEmpty()) {
            return null;
        }
        int n = sortedScores.size();
        if (n % 2 == 1) {
            return sortedScores.get(n / 2).setScale(scale, rounding);
        }
        BigDecimal midSum = sortedScores.get(n / 2 - 1).add(sortedScores.get(n / 2));
        return midSum.divide(BigDecimal.valueOf(2), scale, rounding);
    }

    private PerformanceBands computeBands(
            List<BigDecimal> scores,
            BigDecimal passingThreshold,
            BigDecimal recoveryThreshold
    ) {
        int abovePassing = 0;
        int recoveryRange = 0;
        int belowRecovery = 0;

        for (BigDecimal s : scores) {
            if (s.compareTo(passingThreshold) >= 0) {
                abovePassing++;
            } else if (s.compareTo(recoveryThreshold) >= 0) {
                recoveryRange++;
            } else {
                belowRecovery++;
            }
        }

        BigDecimal passingRate = percentage(abovePassing, scores.size());
        return new PerformanceBands(abovePassing, recoveryRange, belowRecovery, passingRate);
    }

    private List<PeriodTrendMetric> computePeriodTrends(
            List<Grade> grades,
            BigDecimal passingThreshold,
            int scale,
            RoundingMode rounding
    ) {
        Map<Long, List<Grade>> byPeriod = new TreeMap<>();
        for (Grade g : grades) {
            byPeriod.computeIfAbsent(g.getAcademicPeriodId(), k -> new ArrayList<>()).add(g);
        }

        List<PeriodTrendMetric> result = new ArrayList<>();
        BigDecimal previousMean = null;

        for (Map.Entry<Long, List<Grade>> entry : byPeriod.entrySet()) {
            List<Grade> periodGrades = entry.getValue();
            List<BigDecimal> scores = extractSortedScores(periodGrades);
            int graded = scores.size();
            int missing = periodGrades.size() - graded;
            int zeros = countZeros(scores);
            BigDecimal mean = computeMean(scores, scale, rounding);
            int passing = (int) scores.stream().filter(s -> s.compareTo(passingThreshold) >= 0).count();
            BigDecimal passingRate = percentage(passing, graded);

            BigDecimal delta = null;
            String direction = "BASELINE";
            if (mean != null && previousMean != null) {
                delta = mean.subtract(previousMean).setScale(scale, rounding);
                direction = classifyDelta(delta);
            }
            if (mean != null) {
                previousMean = mean;
            }

            result.add(new PeriodTrendMetric(
                    entry.getKey(),
                    graded,
                    missing,
                    zeros,
                    mean,
                    passingRate,
                    delta,
                    direction
            ));
        }
        return result;
    }

    private List<SubjectPerformanceMetric> computeSubjectBreakdown(
            List<Grade> grades,
            BigDecimal passingThreshold,
            int scale,
            RoundingMode rounding
    ) {
        Map<Long, List<Grade>> bySubject = new LinkedHashMap<>();
        grades.stream()
                .sorted(Comparator.comparing(Grade::getSubjectId))
                .forEach(g -> bySubject.computeIfAbsent(g.getSubjectId(), k -> new ArrayList<>()).add(g));

        List<SubjectPerformanceMetric> metrics = new ArrayList<>();
        for (Map.Entry<Long, List<Grade>> entry : bySubject.entrySet()) {
            List<Grade> subjectGrades = entry.getValue();
            List<BigDecimal> scores = extractSortedScores(subjectGrades);
            int graded = scores.size();
            int missing = subjectGrades.size() - graded;
            int zeros = countZeros(scores);
            BigDecimal mean = computeMean(scores, scale, rounding);
            BigDecimal median = computeMedian(scores, scale, rounding);
            BigDecimal min = scores.isEmpty() ? null : scores.get(0);
            BigDecimal max = scores.isEmpty() ? null : scores.get(scores.size() - 1);
            int passing = (int) scores.stream().filter(s -> s.compareTo(passingThreshold) >= 0).count();
            BigDecimal passingRate = percentage(passing, graded);

            metrics.add(new SubjectPerformanceMetric(
                    entry.getKey(),
                    graded,
                    missing,
                    zeros,
                    mean,
                    median,
                    min,
                    max,
                    passingRate
            ));
        }
        return metrics;
    }

    private String resolveOverallTrend(List<PeriodTrendMetric> periodTrends) {
        List<BigDecimal> means = periodTrends.stream()
                .map(PeriodTrendMetric::meanScore)
                .filter(m -> m != null)
                .toList();
        if (means.size() < 2) {
            return "BASELINE";
        }
        BigDecimal delta = means.get(means.size() - 1).subtract(means.get(0));
        return classifyDelta(delta);
    }

    private String classifyDelta(BigDecimal delta) {
        if (delta.compareTo(STABLE_DELTA_THRESHOLD) >= 0) {
            return "IMPROVING";
        }
        if (delta.compareTo(STABLE_DELTA_THRESHOLD.negate()) <= 0) {
            return "DECLINING";
        }
        return "STABLE";
    }

    private BigDecimal percentage(int part, int total) {
        if (total == 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(part)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }
}
