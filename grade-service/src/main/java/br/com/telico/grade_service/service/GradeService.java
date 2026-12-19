package br.com.telico.grade_service.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.grade_service.client.ActivityServiceClient;
import br.com.telico.grade_service.client.ActivityServiceClient.ActivitySummary;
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

@Service
public class GradeService {

    private final GradeRepository gradeRepository;
    private final GradeHistoryRepository historyRepository;
    private final StudentServiceClient studentServiceClient;
    private final ActivityServiceClient activityServiceClient;

    public GradeService(
            GradeRepository gradeRepository,
            GradeHistoryRepository historyRepository,
            StudentServiceClient studentServiceClient,
            ActivityServiceClient activityServiceClient
    ) {
        this.gradeRepository = gradeRepository;
        this.historyRepository = historyRepository;
        this.studentServiceClient = studentServiceClient;
        this.activityServiceClient = activityServiceClient;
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
        return gradeRepository.findFiltered(studentId, activityId, classroomId, subjectId, academicPeriodId, status)
                .stream()
                .map(GradeResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public GradeResponse findById(Long id) {
        return GradeResponse.from(findEntityById(id));
    }

    @Transactional(readOnly = true)
    public List<GradeHistoryResponse> findHistoryByGrade(Long gradeId) {
        findEntityById(gradeId);
        return historyRepository.findByGradeIdOrderByChangedAtDescIdDesc(gradeId)
                .stream()
                .map(GradeHistoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GradeHistoryResponse> findHistoryByStudent(Long studentId) {
        return historyRepository.findByStudentIdOrderByChangedAtDescIdDesc(studentId)
                .stream()
                .map(GradeHistoryResponse::from)
                .toList();
    }

    @Transactional
    public GradeResponse record(RecordGradeRequest request) {
        studentServiceClient.getStudent(request.getStudentId());
        ActivitySummary activity = activityServiceClient.getActivity(request.getActivityId());

        if ("CANCELLED".equalsIgnoreCase(activity.status())) {
            throw new BusinessRuleException("Cannot record grades for a cancelled activity");
        }
        validateScoreBounds(request.getScore(), activity.maxScore());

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
        grade.setStatus(status);
        grade.setFeedback(trimToNull(request.getFeedback()));
        grade.setRecordedAt(now);
        grade.setUpdatedAt(now);

        Grade saved = gradeRepository.saveAndFlush(grade);

        historyRepository.save(new GradeHistory(
                saved.getId(),
                saved.getStudentId(),
                saved.getActivityId(),
                null,
                saved.getScore(),
                null,
                saved.getStatus(),
                trimToNull(request.getReason()) != null ? request.getReason().trim() : "Initial grade entry",
                now
        ));

        return GradeResponse.from(saved);
    }

    @Transactional
    public GradeResponse update(Long id, UpdateGradeRequest request) {
        Grade grade = findEntityById(id);

        if (request.getExpectedVersion() != null && !request.getExpectedVersion().equals(grade.getVersion())) {
            throw new DuplicateResourceException(
                    "Stale grade version: expected " + request.getExpectedVersion()
                            + " but current version is " + grade.getVersion()
            );
        }

        validateScoreBounds(request.getScore(), grade.getActivityMaxScore());

        BigDecimal previousScore = grade.getScore();
        GradeStatus previousStatus = grade.getStatus();
        GradeStatus newStatus = request.getStatus() != null ? request.getStatus() : previousStatus;
        Instant now = Instant.now();

        grade.setScore(request.getScore());
        grade.setStatus(newStatus);
        grade.setFeedback(trimToNull(request.getFeedback()));
        grade.setUpdatedAt(now);

        Grade saved = gradeRepository.saveAndFlush(grade);

        historyRepository.save(new GradeHistory(
                saved.getId(),
                saved.getStudentId(),
                saved.getActivityId(),
                previousScore,
                saved.getScore(),
                previousStatus,
                saved.getStatus(),
                trimToNull(request.getReason()) != null ? request.getReason().trim() : "Grade updated",
                now
        ));

        return GradeResponse.from(saved);
    }

    private Grade findEntityById(Long id) {
        return gradeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grade", id));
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
