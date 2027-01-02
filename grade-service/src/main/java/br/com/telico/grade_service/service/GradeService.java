package br.com.telico.grade_service.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import br.com.telico.grade_service.messaging.GradeEventPublisher; 

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import br.com.telico.grade_service.client.ActivityServiceClient;
import br.com.telico.grade_service.client.ActivityServiceClient.ActivitySummary;
import br.com.telico.grade_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.dto.GradeHistoryResponse;
import br.com.telico.grade_service.dto.GradeResponse;
import br.com.telico.grade_service.dto.RecordGradeRequest;
import br.com.telico.grade_service.dto.UpdateGradeRequest;
import br.com.telico.grade_service.exception.BusinessRuleException;
import br.com.telico.grade_service.exception.DuplicateResourceException;
import br.com.telico.grade_service.exception.ResourceNotFoundException;
import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeHistory;
import br.com.telico.grade_service.model.GradeStatus;
import br.com.telico.grade_service.repository.GradeHistoryRepository;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.security.AuthenticatedUser;
import br.com.telico.grade_service.security.GradeAccessPolicy;

@Service
public class GradeService {

    private final GradeRepository gradeRepository;
    private final GradeHistoryRepository historyRepository;
    private final StudentServiceClient studentServiceClient;
    private final ActivityServiceClient activityServiceClient;
    private final GradeAccessPolicy accessPolicy;
    private final GradeEventPublisher eventPublisher;
    private final MeterRegistry meterRegistry;

    public GradeService(
            GradeRepository gradeRepository,
            GradeHistoryRepository historyRepository,
            StudentServiceClient studentServiceClient,
            ActivityServiceClient activityServiceClient,
            GradeAccessPolicy accessPolicy
    ) {
        this(gradeRepository, historyRepository, studentServiceClient, activityServiceClient, accessPolicy, null, null);
    }

    public GradeService(
            GradeRepository gradeRepository,
            GradeHistoryRepository historyRepository,
            StudentServiceClient studentServiceClient,
            ActivityServiceClient activityServiceClient,
            GradeAccessPolicy accessPolicy,
            GradeEventPublisher eventPublisher
    ) {
        this(gradeRepository, historyRepository, studentServiceClient, activityServiceClient, accessPolicy, eventPublisher, null);
    }

    @Autowired
    public GradeService(
            GradeRepository gradeRepository,
            GradeHistoryRepository historyRepository,
            StudentServiceClient studentServiceClient,
            ActivityServiceClient activityServiceClient,
            GradeAccessPolicy accessPolicy,
            GradeEventPublisher eventPublisher,
            MeterRegistry meterRegistry
    ) {
        this.gradeRepository = gradeRepository;
        this.historyRepository = historyRepository;
        this.studentServiceClient = studentServiceClient;
        this.activityServiceClient = activityServiceClient;
        this.accessPolicy = accessPolicy;
        this.eventPublisher = eventPublisher;
        this.meterRegistry = meterRegistry;
        if (meterRegistry != null) {
            for (String op : List.of("create", "update")) {
                for (GradeStatus st : GradeStatus.values()) {
                    Counter.builder("edutrack_grades_submitted_total")
                            .description("Grades recorded or updated without personal identifiers")
                            .tag("operation", op)
                            .tag("status", st.name())
                            .register(meterRegistry);
                }
            }
        }
    }

    private void recordGradeMetric(String operation, GradeStatus status) {
        if (meterRegistry != null) {
            Counter.builder("edutrack_grades_submitted_total")
                    .description("Grades recorded or updated without personal identifiers")
                    .tag("operation", operation)
                    .tag("status", status != null ? status.name() : "UNKNOWN")
                    .register(meterRegistry)
                    .increment();
        }
    }

    @Transactional(readOnly = true)
    public List<GradeResponse> findAll(
            Long studentId,
            Long activityId,
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            GradeStatus status
    ) {
        GradeStatus effectiveStatus = accessPolicy.mustRestrictToPublishedOnly() ? GradeStatus.PUBLISHED : status;
        List<Grade> candidates = gradeRepository.findFiltered(
                studentId, activityId, classroomId, subjectId, academicPeriodId, effectiveStatus
        );
        return accessPolicy.filterAccessibleGrades(studentId, candidates)
                .stream()
                .map(GradeResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public GradeResponse findById(Long id) {
        Grade grade = findEntityById(id);
        accessPolicy.assertCanReadGrade(grade);
        return GradeResponse.from(grade);
    }

    @Transactional(readOnly = true)
    public List<GradeHistoryResponse> findHistoryByGrade(Long gradeId) {
        Grade grade = findEntityById(gradeId);
        accessPolicy.assertCanWriteAcademicScope(
                grade.getClassroomId(), grade.getSubjectId(), grade.getAcademicPeriodId()
        );
        return historyRepository.findByGradeIdOrderByChangedAtDescIdDesc(gradeId)
                .stream()
                .map(GradeHistoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GradeHistoryResponse> findHistoryByStudent(Long studentId) {
        List<TeachingAssignmentSummary> teacherAssignments = accessPolicy.currentTeacherAssignmentsIfTeacher();
        List<GradeHistory> history = historyRepository.findByStudentIdOrderByChangedAtDescIdDesc(studentId);
        if (teacherAssignments != null) {
            Set<Long> allowedGradeIds = gradeRepository.findFiltered(studentId, null, null, null, null, null)
                    .stream()
                    .filter(g -> teacherAssignments.stream().anyMatch(a ->
                            "ACTIVE".equalsIgnoreCase(a.status())
                                    && g.getClassroomId().equals(a.classroomId())
                                    && g.getSubjectId().equals(a.subjectId())
                                    && g.getAcademicPeriodId().equals(a.academicPeriodId())
                    ))
                    .map(Grade::getId)
                    .collect(Collectors.toSet());
            history = history.stream().filter(h -> allowedGradeIds.contains(h.getGradeId())).toList();
        }
        return history.stream()
                .map(GradeHistoryResponse::from)
                .toList();
    }

    @Transactional
    public GradeResponse record(RecordGradeRequest request) {
        return record(request, null);
    }

    @Transactional
    public GradeResponse record(RecordGradeRequest request, String idempotencyKey) {
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        if (normalizedKey != null) {
            Grade existingByKey = gradeRepository.findByIdempotencyKey(normalizedKey).orElse(null);
            if (existingByKey != null) {
                if (!existingByKey.getStudentId().equals(request.getStudentId())
                        || !existingByKey.getActivityId().equals(request.getActivityId())) {
                    throw new BusinessRuleException(
                            "Idempotency-Key already used for a different student/activity combination"
                    );
                }
                accessPolicy.assertCanWriteAcademicScope(
                        existingByKey.getClassroomId(),
                        existingByKey.getSubjectId(),
                        existingByKey.getAcademicPeriodId()
                );
                return GradeResponse.from(existingByKey);
            }
        }

        studentServiceClient.getStudent(request.getStudentId());
        ActivitySummary activity = activityServiceClient.getActivity(request.getActivityId());

        accessPolicy.assertCanRecordGradeForStudent(
                request.getStudentId(),
                activity.classroomId(),
                activity.subjectId(),
                activity.academicPeriodId()
        );

        if ("CANCELLED".equalsIgnoreCase(activity.status())) {
            throw new BusinessRuleException("Cannot record grades for a cancelled activity");
        }
        boolean excused = Boolean.TRUE.equals(request.getExcused());
        validateExcusedAndScore(excused, request.getScore(), activity.maxScore());

        if (gradeRepository.existsByStudentIdAndActivityId(request.getStudentId(), request.getActivityId())) {
            throw new DuplicateResourceException(
                    "Grade already exists for student " + request.getStudentId()
                            + " and activity " + request.getActivityId()
            );
        }

        GradeStatus status = request.getStatus() != null ? request.getStatus() : GradeStatus.DRAFT;
        Instant now = Instant.now();

        Grade grade = new Grade();
        grade.setStudentId(request.getStudentId());
        grade.setActivityId(activity.id());
        grade.setClassroomId(activity.classroomId());
        grade.setSubjectId(activity.subjectId());
        grade.setAcademicPeriodId(activity.academicPeriodId());
        grade.setActivityTitle(activity.title());
        grade.setActivityType(activity.type());
        grade.setActivityMaxScore(activity.maxScore());
        grade.setActivityWeight(activity.weight() != null ? activity.weight() : BigDecimal.ONE);
        grade.setScore(request.getScore());
        grade.setExcused(excused);
        grade.setIdempotencyKey(normalizedKey);
        grade.setStatus(status);
        grade.setFeedback(trimToNull(request.getFeedback()));
        grade.setRecordedAt(now);
        grade.setUpdatedAt(now);

        Grade saved = gradeRepository.saveAndFlush(grade);

        AuthenticatedUser actor = accessPolicy.currentUser();
        historyRepository.save(new GradeHistory(
                saved.getId(),
                saved.getStudentId(),
                saved.getActivityId(),
                null,
                saved.getScore(),
                null,
                saved.getStatus(),
                trimToNull(request.getReason()) != null ? request.getReason().trim() : "Initial grade entry",
                actor != null ? actor.userId() : "system",
                actor != null ? actor.email() : "system@edutrack.local",
                actor != null ? actor.role() : "SYSTEM",
                now
        ));
        if (eventPublisher != null) {
            eventPublisher.publishGradeCreated(saved);
            if (saved.getStatus() == GradeStatus.PUBLISHED) {
                eventPublisher.publishGradePublished(saved);
            }
        }
        recordGradeMetric("create", saved.getStatus());
        return GradeResponse.from(saved);
    }

    @Transactional
    public GradeResponse update(Long id, UpdateGradeRequest request) {
        Grade grade = findEntityById(id);

        accessPolicy.assertCanWriteAcademicScope(
                grade.getClassroomId(),
                grade.getSubjectId(),
                grade.getAcademicPeriodId()
        );

        if (request.getExpectedVersion() != null && !request.getExpectedVersion().equals(grade.getVersion())) {
            throw new DuplicateResourceException(
                    "Stale grade version: expected " + request.getExpectedVersion()
                            + " but current version is " + grade.getVersion()
            );
        }

        boolean excused = request.getExcused() != null ? request.getExcused() : grade.isExcused();
        validateExcusedAndScore(excused, request.getScore(), grade.getActivityMaxScore());

        BigDecimal previousScore = grade.getScore();
        GradeStatus previousStatus = grade.getStatus();
        GradeStatus newStatus = request.getStatus() != null ? request.getStatus() : previousStatus;
        Instant now = Instant.now();

        grade.setScore(request.getScore());
        grade.setExcused(excused);
        grade.setStatus(newStatus);
        grade.setFeedback(trimToNull(request.getFeedback()));
        grade.setUpdatedAt(now);

        Grade saved = gradeRepository.saveAndFlush(grade);

        AuthenticatedUser actor = accessPolicy.currentUser();
        historyRepository.save(new GradeHistory(
                saved.getId(),
                saved.getStudentId(),
                saved.getActivityId(),
                previousScore,
                saved.getScore(),
                previousStatus,
                saved.getStatus(),
                trimToNull(request.getReason()) != null ? request.getReason().trim() : "Grade updated",
                actor != null ? actor.userId() : "system",
                actor != null ? actor.email() : "system@edutrack.local",
                actor != null ? actor.role() : "SYSTEM",
                now
        ));

        if (eventPublisher != null && previousStatus != GradeStatus.PUBLISHED && saved.getStatus() == GradeStatus.PUBLISHED) {
            eventPublisher.publishGradePublished(saved);
        }

        recordGradeMetric("update", saved.getStatus());
        return GradeResponse.from(saved);
    }

    private Grade findEntityById(Long id) {
        return gradeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grade", id));
    }

    private void validateExcusedAndScore(boolean excused, BigDecimal score, BigDecimal maxScore) {
        if (excused && score != null) {
            throw new BusinessRuleException("Excused assessment cannot have a numeric score; leave score empty or set excused=false");
        }
        validateScoreBounds(score, maxScore);
    }

    private String normalizeIdempotencyKey(String value) {
        String trimmed = trimToNull(value);
        if (trimmed != null && trimmed.length() > 128) {
            throw new BusinessRuleException("Idempotency-Key header must have at most 128 characters");
        }
        return trimmed;
    }

    private void validateScoreBounds(BigDecimal score, BigDecimal maxScore) {
        if (score == null) {
            return;
        }
        if (score.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessRuleException("Score cannot be negative");
        }
        if (maxScore != null && score.compareTo(maxScore) > 0) {
            throw new BusinessRuleException("Score " + score + " exceeds activity maxScore " + maxScore);
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
