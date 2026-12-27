package br.com.telico.classroom_service.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.CopyLessonJournalPreviewResponse;
import br.com.telico.classroom_service.dto.CopyLessonJournalRequest;
import br.com.telico.classroom_service.dto.CopyLessonJournalResultResponse;
import br.com.telico.classroom_service.dto.LessonJournalRequest;
import br.com.telico.classroom_service.dto.LessonJournalResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.DiaryClosureStatus;
import br.com.telico.classroom_service.model.LessonJournalEntry;
import br.com.telico.classroom_service.model.LessonJournalStatus;
import br.com.telico.classroom_service.model.SchoolCalendarEvent;
import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.ClassDiaryClosureRepository;
import br.com.telico.classroom_service.repository.LessonJournalRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;

@Service
public class LessonJournalService {

    private final LessonJournalRepository journalRepository;
    private final TeachingAssignmentRepository assignmentRepository;
    private final SchoolCalendarEventRepository calendarEventRepository;
    private final ClassroomAccessPolicy accessPolicy;
    private final ClassDiaryClosureRepository diaryClosureRepository;

    public LessonJournalService(
            LessonJournalRepository journalRepository,
            TeachingAssignmentRepository assignmentRepository,
            SchoolCalendarEventRepository calendarEventRepository,
            ClassroomAccessPolicy accessPolicy
    ) {
        this(journalRepository, assignmentRepository, calendarEventRepository, accessPolicy, null);
    }

    @Autowired
    public LessonJournalService(
            LessonJournalRepository journalRepository,
            TeachingAssignmentRepository assignmentRepository,
            SchoolCalendarEventRepository calendarEventRepository,
            ClassroomAccessPolicy accessPolicy,
            ClassDiaryClosureRepository diaryClosureRepository
    ) {
        this.journalRepository = journalRepository;
        this.assignmentRepository = assignmentRepository;
        this.calendarEventRepository = calendarEventRepository;
        this.accessPolicy = accessPolicy;
        this.diaryClosureRepository = diaryClosureRepository;
    }

    @Transactional(readOnly = true)
    public List<LessonJournalResponse> listByAssignment(
            Long assignmentId,
            boolean includeCancelled,
            AuthenticatedUser user
    ) {
        TeachingAssignment assignment = requireReadableAssignment(assignmentId, user);
        return journalRepository.findByAssignmentOrdered(assignment.getId()).stream()
                .filter(e -> includeCancelled || e.getStatus() != LessonJournalStatus.CANCELLED)
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public LessonJournalResponse getById(Long id, AuthenticatedUser user) {
        LessonJournalEntry entry = journalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("LessonJournalEntry", id));
        accessPolicy.assertCanAccessTeachingAssignment(entry.getTeachingAssignment(), user);
        return toResponse(entry);
    }

    @Transactional
    public LessonJournalResponse createEntry(
            Long assignmentId,
            LessonJournalRequest request,
            AuthenticatedUser user
    ) {
        TeachingAssignment assignment = requireWritableAssignment(assignmentId, user);
        LessonJournalStatus status = request.getStatus() != null ? request.getStatus() : LessonJournalStatus.RECORDED;
        if (status == LessonJournalStatus.CANCELLED) {
            throw new BusinessRuleException("New lesson journal entries cannot be created with CANCELLED status");
        }
        String dateProblem = checkDateValidity(assignment, request.getLessonDate());
        if (dateProblem != null) {
            throw new BusinessRuleException(dateProblem);
        }

        String scopeKey = LessonJournalEntry.buildActiveScopeKey(assignment.getId(), request.getLessonDate());
        if (journalRepository.existsByActiveScopeKey(scopeKey)) {
            throw new DuplicateResourceException(
                    "An active lesson journal entry already exists for this class on " + request.getLessonDate()
            );
        }

        LessonJournalEntry entry = buildEntry(
                assignment,
                request.getLessonDate(),
                request.getTeachingPeriods(),
                request.getTopic().trim(),
                request.getContentSummary().trim(),
                trimOrNull(request.getMethodology()),
                trimOrNull(request.getHomework()),
                trimOrNull(request.getBnccCodes()),
                status,
                null,
                user
        );
        return toResponse(journalRepository.saveAndFlush(entry));
    }

    @Transactional
    public LessonJournalResponse updateEntry(
            Long id,
            LessonJournalRequest request,
            AuthenticatedUser user
    ) {
        LessonJournalEntry entry = journalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("LessonJournalEntry", id));
        TeachingAssignment assignment = entry.getTeachingAssignment();
        accessPolicy.assertCanAccessTeachingAssignment(assignment, user);

        if (assignment.getAcademicPeriod().getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot edit lesson journal entries in a CLOSED academic period");
        }
        if (entry.getStatus() == LessonJournalStatus.CANCELLED) {
            throw new BusinessRuleException("Cancelled lesson journal entries cannot be edited");
        }
        LessonJournalStatus nextStatus = request.getStatus() != null ? request.getStatus() : entry.getStatus();
        if (nextStatus == LessonJournalStatus.CANCELLED) {
            throw new BusinessRuleException("Use DELETE /lesson-journals/{id} to cancel a lesson journal entry");
        }

        if (!entry.getLessonDate().equals(request.getLessonDate())) {
            String dateProblem = checkDateValidity(assignment, request.getLessonDate());
            if (dateProblem != null) {
                throw new BusinessRuleException(dateProblem);
            }
            String newScopeKey = LessonJournalEntry.buildActiveScopeKey(assignment.getId(), request.getLessonDate());
            if (journalRepository.existsByActiveScopeKey(newScopeKey)) {
                throw new DuplicateResourceException(
                        "An active lesson journal entry already exists for this class on " + request.getLessonDate()
                );
            }
            entry.setLessonDate(request.getLessonDate());
            entry.setActiveScopeKey(newScopeKey);
        }

        entry.setTeachingPeriods(request.getTeachingPeriods());
        entry.setTopic(request.getTopic().trim());
        entry.setContentSummary(request.getContentSummary().trim());
        entry.setMethodology(trimOrNull(request.getMethodology()));
        entry.setHomework(trimOrNull(request.getHomework()));
        entry.setBnccCodes(trimOrNull(request.getBnccCodes()));
        entry.setStatus(nextStatus);
        entry.setRecordedByUserId(user != null ? user.userId() : entry.getRecordedByUserId());
        entry.setRecordedByEmail(user != null ? user.email() : entry.getRecordedByEmail());
        entry.setRecordedByRole(user != null ? user.role() : entry.getRecordedByRole());
        entry.setUpdatedAt(Instant.now());

        return toResponse(journalRepository.saveAndFlush(entry));
    }

    @Transactional
    public LessonJournalResponse cancelEntry(Long id, AuthenticatedUser user) {
        LessonJournalEntry entry = journalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("LessonJournalEntry", id));
        accessPolicy.assertCanAccessTeachingAssignment(entry.getTeachingAssignment(), user);

        if (entry.getTeachingAssignment().getAcademicPeriod().getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot cancel lesson journal entries in a CLOSED academic period");
        }
        if (entry.getStatus() == LessonJournalStatus.CANCELLED) {
            throw new BusinessRuleException("Lesson journal entry is already cancelled");
        }
        entry.setStatus(LessonJournalStatus.CANCELLED);
        entry.setActiveScopeKey(null);
        entry.setUpdatedAt(Instant.now());
        return toResponse(journalRepository.saveAndFlush(entry));
    }

    @Transactional(readOnly = true)
    public CopyLessonJournalPreviewResponse previewCopy(
            Long sourceEntryId,
            CopyLessonJournalRequest request,
            AuthenticatedUser user
    ) {
        LessonJournalEntry source = journalRepository.findById(sourceEntryId)
                .orElseThrow(() -> new ResourceNotFoundException("LessonJournalEntry", sourceEntryId));
        accessPolicy.assertCanAccessTeachingAssignment(source.getTeachingAssignment(), user);
        if (source.getStatus() == LessonJournalStatus.CANCELLED) {
            throw new BusinessRuleException("Cannot copy a CANCELLED lesson journal entry");
        }

        // Default copied entries to DRAFT so copying a plan never silently records an untaught lesson
        LessonJournalStatus targetStatus = request.getTargetStatus() != null
                ? request.getTargetStatus()
                : LessonJournalStatus.DRAFT;
        if (targetStatus == LessonJournalStatus.CANCELLED) {
            throw new BusinessRuleException("Copy targetStatus cannot be CANCELLED");
        }

        List<CopyLessonJournalPreviewResponse.EligibleTarget> eligible = new ArrayList<>();
        List<CopyLessonJournalPreviewResponse.ConflictTarget> conflicts = new ArrayList<>();
        Set<String> seenPairs = new LinkedHashSet<>();

        for (CopyLessonJournalRequest.CopyTarget target : request.getTargets()) {
            String pairKey = LessonJournalEntry.buildActiveScopeKey(target.getTeachingAssignmentId(), target.getLessonDate());
            if (!seenPairs.add(pairKey)) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        target.getTeachingAssignmentId(),
                        "Assignment #" + target.getTeachingAssignmentId(),
                        target.getLessonDate(),
                        "Duplicate destination in the same copy request"
                ));
                continue;
            }

            TeachingAssignment targetAssignment = assignmentRepository.findById(target.getTeachingAssignmentId()).orElse(null);
            if (targetAssignment == null) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        target.getTeachingAssignmentId(),
                        "Assignment #" + target.getTeachingAssignmentId(),
                        target.getLessonDate(),
                        "Teaching assignment not found"
                ));
                continue;
            }

            // Enforce strict per-assignment ownership on every destination
            try {
                accessPolicy.assertCanAccessTeachingAssignment(targetAssignment, user);
            } catch (AccessDeniedException ex) {
                throw ex;
            }

            String label = formatAssignmentLabel(targetAssignment);
            if (targetAssignment.getStatus() != TeachingAssignmentStatus.ACTIVE) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        targetAssignment.getId(), label, target.getLessonDate(),
                        "Destination teaching assignment is INACTIVE"
                ));
                continue;
            }
            if (targetAssignment.getAcademicPeriod().getStatus() == AcademicPeriodStatus.CLOSED) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        targetAssignment.getId(), label, target.getLessonDate(),
                        "Destination academic period is CLOSED"
                ));
                continue;
            }

            String dateProblem = checkDateValidity(targetAssignment, target.getLessonDate());
            if (dateProblem != null) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        targetAssignment.getId(), label, target.getLessonDate(), dateProblem
                ));
                continue;
            }

            if (journalRepository.existsByActiveScopeKey(pairKey)) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        targetAssignment.getId(), label, target.getLessonDate(),
                        "An active lesson journal entry already exists on " + target.getLessonDate()
                ));
                continue;
            }

            eligible.add(new CopyLessonJournalPreviewResponse.EligibleTarget(
                    targetAssignment.getId(),
                    label,
                    target.getLessonDate()
            ));
        }

        boolean canApply = !eligible.isEmpty() && (request.isSkipConflicts() || conflicts.isEmpty());
        return new CopyLessonJournalPreviewResponse(
                source.getId(),
                source.getTopic(),
                targetStatus,
                canApply,
                eligible,
                conflicts
        );
    }

    @Transactional
    public CopyLessonJournalResultResponse applyCopy(
            Long sourceEntryId,
            CopyLessonJournalRequest request,
            AuthenticatedUser user
    ) {
        CopyLessonJournalPreviewResponse preview = previewCopy(sourceEntryId, request, user);
        if (!request.isSkipConflicts() && !preview.conflicts().isEmpty()) {
            boolean hasDuplicate = preview.conflicts().stream()
                    .anyMatch(c -> c.reason().contains("already exists"));
            String message = "Lesson copy blocked by " + preview.conflicts().size() + " conflict(s): "
                    + preview.conflicts().get(0).assignmentLabel() + " (" + preview.conflicts().get(0).lessonDate()
                    + ") — " + preview.conflicts().get(0).reason();
            if (hasDuplicate) {
                throw new DuplicateResourceException(message);
            }
            throw new BusinessRuleException(message);
        }
        if (preview.eligibleTargets().isEmpty()) {
            throw new BusinessRuleException("No eligible destination classes or dates available for copy");
        }

        LessonJournalEntry source = journalRepository.findById(sourceEntryId)
                .orElseThrow(() -> new ResourceNotFoundException("LessonJournalEntry", sourceEntryId));

        List<LessonJournalResponse> created = new ArrayList<>();
        for (CopyLessonJournalPreviewResponse.EligibleTarget target : preview.eligibleTargets()) {
            TeachingAssignment targetAssignment = assignmentRepository.findById(target.teachingAssignmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", target.teachingAssignmentId()));
            LessonJournalEntry copy = buildEntry(
                    targetAssignment,
                    target.lessonDate(),
                    source.getTeachingPeriods(),
                    source.getTopic(),
                    source.getContentSummary(),
                    source.getMethodology(),
                    source.getHomework(),
                    source.getBnccCodes(),
                    preview.targetStatus(),
                    source.getId(),
                    user
            );
            created.add(toResponse(journalRepository.saveAndFlush(copy)));
        }

        return new CopyLessonJournalResultResponse(
                created.size(),
                preview.conflicts().size(),
                created,
                preview.conflicts()
        );
    }

    private TeachingAssignment requireReadableAssignment(Long assignmentId, AuthenticatedUser user) {
        TeachingAssignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", assignmentId));
        accessPolicy.assertCanAccessTeachingAssignment(assignment, user);
        return assignment;
    }

    private TeachingAssignment requireWritableAssignment(Long assignmentId, AuthenticatedUser user) {
        TeachingAssignment assignment = requireReadableAssignment(assignmentId, user);
        if (assignment.getStatus() != TeachingAssignmentStatus.ACTIVE) {
            throw new BusinessRuleException("Cannot record lesson journal on an INACTIVE teaching assignment");
        }
        if (assignment.getAcademicPeriod().getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot record lesson journal in a CLOSED academic period");
        }
        assertDiaryOpenForWrite(assignment, user);
        return assignment;
    }

    private void assertDiaryOpenForWrite(TeachingAssignment assignment, AuthenticatedUser user) {
        if (diaryClosureRepository != null) {
            diaryClosureRepository.findByTeachingAssignmentId(assignment.getId()).ifPresent(closure -> {
                if (closure.getStatus() == DiaryClosureStatus.CLOSED) {
                    throw new BusinessRuleException("Class diary is CLOSED — ask a school manager to reopen before editing lessons");
                }
                if (closure.getStatus() == DiaryClosureStatus.SUBMITTED && user != null && !user.isManager()) {
                    throw new BusinessRuleException("Class diary is SUBMITTED for closure — ask a school manager to reopen before editing lessons");
                }
            });
        }
    }

    private String checkDateValidity(TeachingAssignment assignment, LocalDate lessonDate) {
        AcademicPeriod period = assignment.getAcademicPeriod();
        if (lessonDate.isBefore(period.getStartDate()) || lessonDate.isAfter(period.getEndDate())) {
            return "Lesson date " + lessonDate + " must be within academic period range ["
                    + period.getStartDate() + " to " + period.getEndDate() + "]";
        }
        String classroomSchool = normalizeCode(assignment.getClassroom().getSchoolCode());
        Long classroomId = assignment.getClassroom().getId();
        List<SchoolCalendarEvent> eventsOnDate = calendarEventRepository.findAllByOrderByEventDateAscIdAsc().stream()
                .filter(SchoolCalendarEvent::isActive)
                .filter(e -> e.getAcademicPeriod().getId().equals(period.getId()))
                .filter(e -> e.getEventDate().equals(lessonDate))
                .toList();

        boolean hasInstructionalOverride = eventsOnDate.stream()
                .filter(e -> e.getEventType() == SchoolCalendarEventType.MAKE_UP_SATURDAY
                        || e.getEventType() == SchoolCalendarEventType.INSTRUCTIONAL_DAY)
                .anyMatch(e -> (e.getClassroom() != null && e.getClassroom().getId().equals(classroomId))
                        || (e.getClassroom() == null && matchesSchool(e.getSchoolCode(), classroomSchool)));

        if (!hasInstructionalOverride) {
            SchoolCalendarEvent blocking = eventsOnDate.stream()
                    .filter(e -> e.getClassroom() == null)
                    .filter(e -> e.getEventType() == SchoolCalendarEventType.HOLIDAY
                            || e.getEventType() == SchoolCalendarEventType.RECESS)
                    .filter(e -> matchesSchool(e.getSchoolCode(), classroomSchool))
                    .findFirst()
                    .orElse(null);
            if (blocking != null) {
                return "Date conflicts with active school-wide " + blocking.getEventType() + " (" + blocking.getTitle() + ")";
            }
        }
        return null;
    }

    private LessonJournalEntry buildEntry(
            TeachingAssignment assignment,
            LocalDate lessonDate,
            Integer teachingPeriods,
            String topic,
            String contentSummary,
            String methodology,
            String homework,
            String bnccCodes,
            LessonJournalStatus status,
            Long copiedFromEntryId,
            AuthenticatedUser user
    ) {
        Instant now = Instant.now();
        LessonJournalEntry entry = new LessonJournalEntry();
        entry.setTeachingAssignment(assignment);
        entry.setLessonDate(lessonDate);
        entry.setTeachingPeriods(teachingPeriods);
        entry.setTopic(topic);
        entry.setContentSummary(contentSummary);
        entry.setMethodology(methodology);
        entry.setHomework(homework);
        entry.setBnccCodes(bnccCodes);
        entry.setStatus(status);
        entry.setActiveScopeKey(LessonJournalEntry.buildActiveScopeKey(assignment.getId(), lessonDate));
        entry.setCopiedFromEntryId(copiedFromEntryId);
        entry.setRecordedByUserId(user != null ? user.userId() : null);
        entry.setRecordedByEmail(user != null ? user.email() : null);
        entry.setRecordedByRole(user != null ? user.role() : null);
        entry.setCreatedAt(now);
        entry.setUpdatedAt(now);
        return entry;
    }

    private LessonJournalResponse toResponse(LessonJournalEntry e) {
        TeachingAssignment ta = e.getTeachingAssignment();
        return new LessonJournalResponse(
                e.getId(),
                ta.getId(),
                ta.getClassroom().getId(),
                formatClassroomLabel(ta.getClassroom()),
                ta.getSubject().getId(),
                ta.getSubject().getName() + " (" + ta.getSubject().getCode() + ")",
                ta.getAcademicPeriod().getId(),
                ta.getAcademicPeriod().getCode(),
                e.getLessonDate(),
                e.getTeachingPeriods(),
                e.getTopic(),
                e.getContentSummary(),
                e.getMethodology(),
                e.getHomework(),
                e.getBnccCodes(),
                e.getStatus(),
                e.getCopiedFromEntryId(),
                e.getRecordedByEmail(),
                e.getRecordedByRole(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }

    private String formatAssignmentLabel(TeachingAssignment ta) {
        return formatClassroomLabel(ta.getClassroom()) + " — " + ta.getSubject().getName()
                + " (" + ta.getAcademicPeriod().getCode() + ")";
    }

    private String formatClassroomLabel(Classroom classroom) {
        String schoolPrefix = classroom.getSchoolCode() != null && !classroom.getSchoolCode().isBlank()
                ? classroom.getSchoolCode() + " · "
                : "";
        return schoolPrefix + classroom.getGrade() + " " + classroom.getName()
                + " (" + classroom.getShift() + ", " + classroom.getSchoolYear() + ")";
    }

    private boolean matchesSchool(String eventSchool, String classroomSchool) {
        String normEvent = normalizeCode(eventSchool);
        return normEvent == null || classroomSchool == null || normEvent.equalsIgnoreCase(classroomSchool);
    }

    private String normalizeCode(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase();
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
