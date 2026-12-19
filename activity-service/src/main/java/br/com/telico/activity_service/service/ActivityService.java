package br.com.telico.activity_service.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.activity_service.client.ClassroomServiceClient;
import br.com.telico.activity_service.client.ClassroomServiceClient.AcademicPeriodSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.SubjectSummary;
import br.com.telico.activity_service.client.ClassroomServiceClient.TeachingAssignmentSummary;
import br.com.telico.activity_service.dto.ActivityRequest;
import br.com.telico.activity_service.dto.ActivityResponse;
import br.com.telico.activity_service.exception.BusinessRuleException;
import br.com.telico.activity_service.exception.DuplicateResourceException;
import br.com.telico.activity_service.exception.ResourceNotFoundException;
import br.com.telico.activity_service.model.Activity;
import br.com.telico.activity_service.model.ActivityStatus;
import br.com.telico.activity_service.model.ActivityType;
import br.com.telico.activity_service.repository.ActivityRepository;

@Service
public class ActivityService {

    private final ActivityRepository activityRepository;
    private final ClassroomServiceClient classroomServiceClient;

    public ActivityService(ActivityRepository activityRepository, ClassroomServiceClient classroomServiceClient) {
        this.activityRepository = activityRepository;
        this.classroomServiceClient = classroomServiceClient;
    }

    @Transactional(readOnly = true)
    public List<ActivityResponse> findAll(
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            Long teachingAssignmentId,
            ActivityType type,
            ActivityStatus status
    ) {
        return activityRepository.findFiltered(
                        classroomId, subjectId, academicPeriodId, teachingAssignmentId, type, status
                )
                .stream()
                .map(ActivityResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ActivityResponse findById(Long id) {
        return ActivityResponse.from(findEntityById(id));
    }

    @Transactional
    public ActivityResponse create(ActivityRequest request) {
        ActivityStatus initialStatus = request.getStatus() != null ? request.getStatus() : ActivityStatus.DRAFT;
        if (initialStatus == ActivityStatus.CLOSED || initialStatus == ActivityStatus.CANCELLED) {
            throw new BusinessRuleException("New activities must start in DRAFT or PUBLISHED status");
        }

        validateAcademicReferences(request);

        String trimmedTitle = request.getTitle().trim();
        String activeKey = Activity.buildActiveKey(
                request.getClassroomId(),
                request.getSubjectId(),
                request.getAcademicPeriodId(),
                trimmedTitle,
                request.getDueDate()
        );
        if (activityRepository.existsByActiveActivityKey(activeKey)) {
            throw new DuplicateResourceException(
                    "An active activity with the same title and dueDate already exists for this classroom, subject and academic period"
            );
        }

        Instant now = Instant.now();
        Activity activity = new Activity();
        activity.setTitle(trimmedTitle);
        activity.setDescription(trimToNull(request.getDescription()));
        activity.setType(request.getType());
        activity.setStatus(initialStatus);
        activity.setClassroomId(request.getClassroomId());
        activity.setSubjectId(request.getSubjectId());
        activity.setAcademicPeriodId(request.getAcademicPeriodId());
        activity.setTeachingAssignmentId(request.getTeachingAssignmentId());
        activity.setMaxScore(request.getMaxScore());
        activity.setWeight(request.getWeight() != null ? request.getWeight() : BigDecimal.ONE);
        activity.setDueDate(request.getDueDate());
        activity.setDueTime(request.getDueTime());
        activity.setActiveActivityKey(activeKey);
        activity.setCreatedAt(now);
        activity.setUpdatedAt(now);

        return ActivityResponse.from(activityRepository.saveAndFlush(activity));
    }

    @Transactional
    public ActivityResponse update(Long id, ActivityRequest request) {
        Activity activity = findEntityById(id);
        if (activity.getStatus() == ActivityStatus.CLOSED || activity.getStatus() == ActivityStatus.CANCELLED) {
            throw new BusinessRuleException("Activities in " + activity.getStatus() + " status cannot be modified");
        }

        ActivityStatus targetStatus = request.getStatus() != null ? request.getStatus() : activity.getStatus();
        validateStatusTransition(activity.getStatus(), targetStatus);
        validateAcademicReferences(request);

        String trimmedTitle = request.getTitle().trim();
        String activeKey = targetStatus == ActivityStatus.CANCELLED
                ? null
                : Activity.buildActiveKey(
                        request.getClassroomId(),
                        request.getSubjectId(),
                        request.getAcademicPeriodId(),
                        trimmedTitle,
                        request.getDueDate()
                );

        if (activeKey != null) {
            activityRepository.findByActiveActivityKey(activeKey)
                    .filter(existing -> !existing.getId().equals(id))
                    .ifPresent(existing -> {
                        throw new DuplicateResourceException(
                                "An active activity with the same title and dueDate already exists for this classroom, subject and academic period"
                        );
                    });
        }

        activity.setTitle(trimmedTitle);
        activity.setDescription(trimToNull(request.getDescription()));
        activity.setType(request.getType());
        activity.setStatus(targetStatus);
        activity.setClassroomId(request.getClassroomId());
        activity.setSubjectId(request.getSubjectId());
        activity.setAcademicPeriodId(request.getAcademicPeriodId());
        activity.setTeachingAssignmentId(request.getTeachingAssignmentId());
        activity.setMaxScore(request.getMaxScore());
        activity.setWeight(request.getWeight() != null ? request.getWeight() : BigDecimal.ONE);
        activity.setDueDate(request.getDueDate());
        activity.setDueTime(request.getDueTime());
        activity.setActiveActivityKey(activeKey);
        activity.setUpdatedAt(Instant.now());

        return ActivityResponse.from(activityRepository.saveAndFlush(activity));
    }

    @Transactional
    public ActivityResponse updateStatus(Long id, ActivityStatus targetStatus) {
        Activity activity = findEntityById(id);
        validateStatusTransition(activity.getStatus(), targetStatus);
        activity.setStatus(targetStatus);
        if (targetStatus == ActivityStatus.CANCELLED) {
            activity.setActiveActivityKey(null);
        }
        activity.setUpdatedAt(Instant.now());
        return ActivityResponse.from(activityRepository.saveAndFlush(activity));
    }

    @Transactional
    public void cancel(Long id) {
        Activity activity = findEntityById(id);
        if (activity.getStatus() == ActivityStatus.CLOSED) {
            throw new BusinessRuleException("Closed activities cannot be cancelled");
        }
        activity.setStatus(ActivityStatus.CANCELLED);
        activity.setActiveActivityKey(null);
        activity.setUpdatedAt(Instant.now());
        activityRepository.saveAndFlush(activity);
    }

    private Activity findEntityById(Long id) {
        return activityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Activity", id));
    }

    private void validateAcademicReferences(ActivityRequest request) {
        classroomServiceClient.getClassroom(request.getClassroomId());

        SubjectSummary subject = classroomServiceClient.getSubject(request.getSubjectId());
        if (!Boolean.TRUE.equals(subject.active())) {
            throw new BusinessRuleException("Inactive subject cannot be associated with an activity");
        }

        AcademicPeriodSummary period = classroomServiceClient.getAcademicPeriod(request.getAcademicPeriodId());
        if ("CLOSED".equalsIgnoreCase(period.status())) {
            throw new BusinessRuleException("Cannot schedule or modify activities in a closed academic period");
        }

        LocalDate dueDate = request.getDueDate();
        if (period.startDate() != null && dueDate.isBefore(period.startDate())
                || period.endDate() != null && dueDate.isAfter(period.endDate())) {
            throw new BusinessRuleException(
                    "Activity dueDate must fall within the academic period range ("
                            + period.startDate() + " to " + period.endDate() + ")"
            );
        }

        if (request.getTeachingAssignmentId() != null) {
            TeachingAssignmentSummary assignment =
                    classroomServiceClient.getTeachingAssignment(request.getTeachingAssignmentId());
            if (!"ACTIVE".equalsIgnoreCase(assignment.status())) {
                throw new BusinessRuleException("Inactive teaching assignment cannot be used for an activity");
            }
            if (!request.getClassroomId().equals(assignment.classroomId())
                    || !request.getSubjectId().equals(assignment.subjectId())
                    || !request.getAcademicPeriodId().equals(assignment.academicPeriodId())) {
                throw new BusinessRuleException(
                        "Teaching assignment " + assignment.id()
                                + " does not match the provided classroomId, subjectId and academicPeriodId"
                );
            }
        }
    }

    private void validateStatusTransition(ActivityStatus current, ActivityStatus target) {
        if (current == target) {
            return;
        }
        if (current == ActivityStatus.CLOSED || current == ActivityStatus.CANCELLED) {
            throw new BusinessRuleException("Activity in terminal status " + current + " cannot transition to " + target);
        }
        if (current == ActivityStatus.PUBLISHED && target == ActivityStatus.DRAFT) {
            throw new BusinessRuleException("Published activity cannot revert to DRAFT");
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
