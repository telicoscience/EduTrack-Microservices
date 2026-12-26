package br.com.telico.grade_service.service;

import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.grade_service.dto.AnalyticsDtos.AnalyticsOverviewResponse;
import br.com.telico.grade_service.dto.AnalyticsDtos.DataQualityReport;
import br.com.telico.grade_service.dto.AnalyticsDtos.StudentProgressTrendResponse;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.model.GradingPolicy;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.security.AuthenticatedUser;
import br.com.telico.grade_service.security.GradeAccessPolicy;

@Service
public class LearningAnalyticsService {

    private final GradeRepository gradeRepository;
    private final GradingPolicyService gradingPolicyService;
    private final LearningAnalyticsEngine analyticsEngine;
    private final GradeAccessPolicy accessPolicy;

    public LearningAnalyticsService(
            GradeRepository gradeRepository,
            GradingPolicyService gradingPolicyService,
            LearningAnalyticsEngine analyticsEngine,
            GradeAccessPolicy accessPolicy
    ) {
        this.gradeRepository = gradeRepository;
        this.gradingPolicyService = gradingPolicyService;
        this.analyticsEngine = analyticsEngine;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse getOverview(
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            boolean publishedOnly
    ) {
        AuthenticatedUser caller = assertStaffViewer();
        GradeStatus statusFilter = publishedOnly ? GradeStatus.PUBLISHED : null;
        List<Grade> candidates = gradeRepository.findFiltered(
                null, null, classroomId, subjectId, academicPeriodId, statusFilter
        );
        List<Grade> accessible = accessPolicy.filterAccessibleGrades(null, candidates);
        GradingPolicy policy = gradingPolicyService.resolvePolicyForPeriod(academicPeriodId);
        String viewerRole = caller != null ? caller.role() : "SYSTEM";

        return analyticsEngine.buildOverview(
                viewerRole, classroomId, subjectId, academicPeriodId, publishedOnly, accessible, policy
        );
    }

    @Transactional(readOnly = true)
    public DataQualityReport getDataQuality(
            Long classroomId,
            Long subjectId,
            Long academicPeriodId
    ) {
        assertStaffViewer();
        List<Grade> candidates = gradeRepository.findFiltered(
                null, null, classroomId, subjectId, academicPeriodId, null
        );
        List<Grade> accessible = accessPolicy.filterAccessibleGrades(null, candidates);
        return analyticsEngine.buildDataQualityReport(accessible);
    }

    @Transactional(readOnly = true)
    public StudentProgressTrendResponse getStudentTrends(
            Long studentId,
            Long subjectId,
            boolean publishedOnly
    ) {
        accessPolicy.assertCanReadStudentAcademicData(studentId);
        boolean effectivePublishedOnly = publishedOnly || accessPolicy.mustRestrictToPublishedOnly();
        GradeStatus statusFilter = effectivePublishedOnly ? GradeStatus.PUBLISHED : null;
        List<Grade> candidates = gradeRepository.findFiltered(
                studentId, null, null, subjectId, null, statusFilter
        );
        List<Grade> accessible = accessPolicy.filterAccessibleGrades(studentId, candidates);
        GradingPolicy policy = gradingPolicyService.resolvePolicyForPeriod(null);

        return analyticsEngine.buildStudentTrends(studentId, subjectId, effectivePublishedOnly, accessible, policy);
    }

    private AuthenticatedUser assertStaffViewer() {
        AuthenticatedUser caller = accessPolicy.currentUser();
        if (caller != null && !caller.isManager() && !caller.isTeacher()) {
            throw new AccessDeniedException("Class and institutional analytics are restricted to teachers and managers");
        }
        return caller;
    }
}
