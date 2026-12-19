package br.com.telico.grade_service.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.client.StudentServiceClient.StudentSummary;
import br.com.telico.grade_service.dto.ReportCardResponse;
import br.com.telico.grade_service.dto.ReportCardResponse.SubjectReportEntry;
import br.com.telico.grade_service.dto.StudentAverageResponse;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.model.GradingPolicy;
import br.com.telico.grade_service.repository.GradeRepository;

@Service
public class ReportCardService {

    private final GradeRepository gradeRepository;
    private final GradingPolicyService gradingPolicyService;
    private final GradeCalculationEngine calculationEngine;
    private final StudentServiceClient studentServiceClient;

    public ReportCardService(
            GradeRepository gradeRepository,
            GradingPolicyService gradingPolicyService,
            GradeCalculationEngine calculationEngine,
            StudentServiceClient studentServiceClient
    ) {
        this.gradeRepository = gradeRepository;
        this.gradingPolicyService = gradingPolicyService;
        this.calculationEngine = calculationEngine;
        this.studentServiceClient = studentServiceClient;
    }

    @Transactional(readOnly = true)
    public ReportCardResponse generateReportCard(Long studentId, Long academicPeriodId, boolean publishedOnly) {
        StudentSummary student = studentServiceClient.getStudent(studentId);
        GradeStatus statusFilter = publishedOnly ? GradeStatus.PUBLISHED : null;
        List<Grade> grades = gradeRepository.findFiltered(studentId, null, null, null, academicPeriodId, statusFilter);

        Map<String, List<Grade>> grouped = new LinkedHashMap<>();
        for (Grade g : grades) {
            String key = g.getAcademicPeriodId() + ":" + g.getSubjectId();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(g);
        }

        List<SubjectReportEntry> subjects = new ArrayList<>();
        int totalGraded = 0;
        int totalMissing = 0;
        int totalZero = 0;
        BigDecimal subjectAverageSum = BigDecimal.ZERO;
        int subjectAverageCount = 0;

        for (List<Grade> group : grouped.values()) {
            Grade first = group.get(0);
            GradingPolicy policy = gradingPolicyService.resolvePolicyForPeriod(first.getAcademicPeriodId());
            SubjectReportEntry entry = calculationEngine.calculateSubjectReport(
                    first.getAcademicPeriodId(),
                    first.getSubjectId(),
                    first.getClassroomId(),
                    group,
                    policy
            );
            subjects.add(entry);
            totalGraded += entry.gradedCount();
            totalMissing += entry.missingCount();
            totalZero += entry.zeroCount();
            if (entry.finalAverage() != null) {
                subjectAverageSum = subjectAverageSum.add(entry.finalAverage());
                subjectAverageCount++;
            }
        }

        GradingPolicy summaryPolicy = gradingPolicyService.resolvePolicyForPeriod(academicPeriodId);
        BigDecimal overallAverage = subjectAverageCount > 0
                ? subjectAverageSum.divide(
                        BigDecimal.valueOf(subjectAverageCount),
                        summaryPolicy.getRoundingScale(),
                        summaryPolicy.getRoundingStrategy().toRoundingMode()
                )
                : null;

        return new ReportCardResponse(
                student.id(),
                student.name(),
                student.registration(),
                academicPeriodId,
                publishedOnly,
                overallAverage,
                totalGraded,
                totalMissing,
                totalZero,
                subjects
        );
    }

    @Transactional(readOnly = true)
    public StudentAverageResponse calculateStudentAverage(
            Long studentId,
            Long academicPeriodId,
            Long subjectId,
            boolean publishedOnly
    ) {
        GradeStatus statusFilter = publishedOnly ? GradeStatus.PUBLISHED : null;
        List<Grade> grades = gradeRepository.findFiltered(studentId, null, null, subjectId, academicPeriodId, statusFilter);

        if (grades.isEmpty()) {
            return new StudentAverageResponse(
                    studentId, academicPeriodId, subjectId, publishedOnly, null, 0, 0, 0, "PROVISIONAL"
            );
        }

        if (subjectId != null) {
            Grade first = grades.get(0);
            GradingPolicy policy = gradingPolicyService.resolvePolicyForPeriod(first.getAcademicPeriodId());
            SubjectReportEntry entry = calculationEngine.calculateSubjectReport(
                    first.getAcademicPeriodId(), subjectId, first.getClassroomId(), grades, policy
            );
            return new StudentAverageResponse(
                    studentId,
                    first.getAcademicPeriodId(),
                    subjectId,
                    publishedOnly,
                    entry.finalAverage(),
                    entry.gradedCount(),
                    entry.missingCount(),
                    entry.zeroCount(),
                    entry.publicationStatus()
            );
        }

        Map<String, List<Grade>> grouped = new LinkedHashMap<>();
        for (Grade g : grades) {
            grouped.computeIfAbsent(g.getAcademicPeriodId() + ":" + g.getSubjectId(), k -> new ArrayList<>()).add(g);
        }

        BigDecimal sum = BigDecimal.ZERO;
        int avgCount = 0;
        int graded = 0;
        int missing = 0;
        int zero = 0;
        boolean allFinal = true;

        for (List<Grade> group : grouped.values()) {
            Grade first = group.get(0);
            GradingPolicy policy = gradingPolicyService.resolvePolicyForPeriod(first.getAcademicPeriodId());
            SubjectReportEntry entry = calculationEngine.calculateSubjectReport(
                    first.getAcademicPeriodId(), first.getSubjectId(), first.getClassroomId(), group, policy
            );
            graded += entry.gradedCount();
            missing += entry.missingCount();
            zero += entry.zeroCount();
            if (!"FINAL".equals(entry.publicationStatus())) {
                allFinal = false;
            }
            if (entry.finalAverage() != null) {
                sum = sum.add(entry.finalAverage());
                avgCount++;
            }
        }

        GradingPolicy summaryPolicy = gradingPolicyService.resolvePolicyForPeriod(academicPeriodId);
        BigDecimal overall = avgCount > 0
                ? sum.divide(
                        BigDecimal.valueOf(avgCount),
                        summaryPolicy.getRoundingScale(),
                        RoundingMode.valueOf(summaryPolicy.getRoundingStrategy().name())
                )
                : null;

        return new StudentAverageResponse(
                studentId,
                academicPeriodId,
                null,
                publishedOnly,
                overall,
                graded,
                missing,
                zero,
                allFinal && graded > 0 ? "FINAL" : "PROVISIONAL"
        );
    }
}
