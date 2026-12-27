package br.com.telico.classroom_service.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.ApplyTeachingPlanPreviewResponse;
import br.com.telico.classroom_service.dto.ApplyTeachingPlanRequest;
import br.com.telico.classroom_service.dto.ApplyTeachingPlanResultResponse;
import br.com.telico.classroom_service.dto.BnccSkillRequest;
import br.com.telico.classroom_service.dto.BnccSkillResponse;
import br.com.telico.classroom_service.dto.CopyLessonJournalPreviewResponse;
import br.com.telico.classroom_service.dto.CopyLessonJournalRequest;
import br.com.telico.classroom_service.dto.LessonJournalRequest;
import br.com.telico.classroom_service.dto.LessonJournalResponse;
import br.com.telico.classroom_service.dto.TeachingPlanRequest;
import br.com.telico.classroom_service.dto.TeachingPlanResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.BnccSkill;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.LessonJournalEntry;
import br.com.telico.classroom_service.model.LessonJournalStatus;
import br.com.telico.classroom_service.model.SchoolCalendarEvent;
import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.model.TeachingPlan;
import br.com.telico.classroom_service.repository.BnccSkillRepository;
import br.com.telico.classroom_service.repository.LessonJournalRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.repository.TeachingPlanRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;

@Service
public class TeachingPlanService {

    private final TeachingPlanRepository planRepository;
    private final BnccSkillRepository bnccSkillRepository;
    private final SubjectRepository subjectRepository;
    private final TeachingAssignmentRepository assignmentRepository;
    private final LessonJournalRepository journalRepository;
    private final SchoolCalendarEventRepository calendarEventRepository;
    private final LessonJournalService lessonJournalService;
    private final ClassroomAccessPolicy accessPolicy;

    public TeachingPlanService(
            TeachingPlanRepository planRepository,
            BnccSkillRepository bnccSkillRepository,
            SubjectRepository subjectRepository,
            TeachingAssignmentRepository assignmentRepository,
            LessonJournalRepository journalRepository,
            SchoolCalendarEventRepository calendarEventRepository,
            LessonJournalService lessonJournalService,
            ClassroomAccessPolicy accessPolicy
    ) {
        this.planRepository = planRepository;
        this.bnccSkillRepository = bnccSkillRepository;
        this.subjectRepository = subjectRepository;
        this.assignmentRepository = assignmentRepository;
        this.journalRepository = journalRepository;
        this.calendarEventRepository = calendarEventRepository;
        this.lessonJournalService = lessonJournalService;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    public List<BnccSkillResponse> searchBnccSkills(String query, String subjectCode, String gradeLevel) {
        String q = normalizeLower(query);
        String subj = normalizeLower(subjectCode);
        String grade = normalizeLower(gradeLevel);

        return bnccSkillRepository.findAllByOrderByCodeAsc().stream()
                .filter(BnccSkill::isActive)
                .filter(s -> subj == null
                        || (s.getSubjectCode() != null && s.getSubjectCode().toLowerCase(Locale.ROOT).contains(subj)))
                .filter(s -> grade == null || s.getGradeLevel().toLowerCase(Locale.ROOT).contains(grade))
                .filter(s -> q == null
                        || s.getCode().toLowerCase(Locale.ROOT).contains(q)
                        || s.getDescription().toLowerCase(Locale.ROOT).contains(q)
                        || s.getKnowledgeArea().toLowerCase(Locale.ROOT).contains(q)
                        || s.getGradeLevel().toLowerCase(Locale.ROOT).contains(q))
                .map(this::toSkillResponse)
                .toList();
    }

    @Transactional
    public BnccSkillResponse createBnccSkill(BnccSkillRequest request) {
        String code = request.getCode().trim().toUpperCase(Locale.ROOT);
        if (bnccSkillRepository.existsByCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("BNCC skill already exists with code: " + code);
        }
        BnccSkill skill = new BnccSkill(
                code,
                request.getKnowledgeArea().trim(),
                request.getSubjectCode() != null && !request.getSubjectCode().isBlank()
                        ? request.getSubjectCode().trim().toUpperCase(Locale.ROOT)
                        : null,
                request.getGradeLevel().trim(),
                request.getDescription().trim()
        );
        return toSkillResponse(bnccSkillRepository.saveAndFlush(skill));
    }

    @Transactional(readOnly = true)
    public List<TeachingPlanResponse> listPlans(
            Long subjectId,
            String query,
            boolean includeArchived,
            AuthenticatedUser user
    ) {
        Long currentTeacherId = accessPolicy.resolveCurrentTeacherIdOrNull(user);
        String q = normalizeLower(query);
        Map<String, BnccSkill> skillsByCode = bnccSkillRepository.findAllByOrderByCodeAsc().stream()
                .collect(Collectors.toMap(s -> s.getCode().toUpperCase(Locale.ROOT), s -> s, (a, b) -> a));

        return planRepository.findAllWithSubjectOrdered().stream()
                .filter(p -> includeArchived || p.isActive())
                .filter(p -> user.isManager()
                        || p.isSharedWithSchool()
                        || (currentTeacherId != null && Objects.equals(p.getOwnerTeacherId(), currentTeacherId)))
                .filter(p -> subjectId == null || p.getSubject().getId().equals(subjectId))
                .filter(p -> q == null
                        || p.getTitle().toLowerCase(Locale.ROOT).contains(q)
                        || p.getContentOutline().toLowerCase(Locale.ROOT).contains(q)
                        || (p.getBnccCodes() != null && p.getBnccCodes().toLowerCase(Locale.ROOT).contains(q)))
                .map(p -> toPlanResponse(p, skillsByCode))
                .toList();
    }

    @Transactional
    public TeachingPlanResponse createPlan(TeachingPlanRequest request, AuthenticatedUser user) {
        Subject subject = subjectRepository.findById(request.getSubjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject", request.getSubjectId()));
        if (!Boolean.TRUE.equals(subject.getActive())) {
            throw new BusinessRuleException("Cannot create a teaching plan for an INACTIVE subject");
        }

        Long ownerTeacherId = user.isTeacher() ? accessPolicy.resolveCurrentTeacherIdOrNull(user) : null;
        Instant now = Instant.now();
        TeachingPlan plan = new TeachingPlan();
        plan.setSubject(subject);
        plan.setTitle(request.getTitle().trim());
        plan.setGradeLevel(request.getGradeLevel().trim());
        plan.setEstimatedPeriods(request.getEstimatedPeriods());
        plan.setObjectives(trimOrNull(request.getObjectives()));
        plan.setContentOutline(request.getContentOutline().trim());
        plan.setMethodology(trimOrNull(request.getMethodology()));
        plan.setResources(trimOrNull(request.getResources()));
        plan.setHomework(trimOrNull(request.getHomework()));
        plan.setBnccCodes(normalizeCodesToCsv(request.getBnccCodes()));
        plan.setOwnerTeacherId(ownerTeacherId);
        plan.setSharedWithSchool(request.isSharedWithSchool());
        plan.setActive(true);
        plan.setCreatedByEmail(user != null ? user.email() : null);
        plan.setCreatedAt(now);
        plan.setUpdatedAt(now);

        TeachingPlan saved = planRepository.saveAndFlush(plan);
        return toPlanResponse(saved, loadSkillsMap());
    }

    @Transactional
    public TeachingPlanResponse updatePlan(Long id, TeachingPlanRequest request, AuthenticatedUser user) {
        TeachingPlan plan = planRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingPlan", id));
        assertCanMutatePlan(plan, user);

        Subject subject = subjectRepository.findById(request.getSubjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject", request.getSubjectId()));
        plan.setSubject(subject);
        plan.setTitle(request.getTitle().trim());
        plan.setGradeLevel(request.getGradeLevel().trim());
        plan.setEstimatedPeriods(request.getEstimatedPeriods());
        plan.setObjectives(trimOrNull(request.getObjectives()));
        plan.setContentOutline(request.getContentOutline().trim());
        plan.setMethodology(trimOrNull(request.getMethodology()));
        plan.setResources(trimOrNull(request.getResources()));
        plan.setHomework(trimOrNull(request.getHomework()));
        plan.setBnccCodes(normalizeCodesToCsv(request.getBnccCodes()));
        plan.setSharedWithSchool(request.isSharedWithSchool());
        plan.setUpdatedAt(Instant.now());

        return toPlanResponse(planRepository.saveAndFlush(plan), loadSkillsMap());
    }

    @Transactional
    public TeachingPlanResponse archivePlan(Long id, AuthenticatedUser user) {
        TeachingPlan plan = planRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingPlan", id));
        assertCanMutatePlan(plan, user);
        plan.setActive(false);
        plan.setUpdatedAt(Instant.now());
        return toPlanResponse(planRepository.saveAndFlush(plan), loadSkillsMap());
    }

    @Transactional(readOnly = true)
    public ApplyTeachingPlanPreviewResponse previewApply(
            Long planId,
            ApplyTeachingPlanRequest request,
            AuthenticatedUser user
    ) {
        TeachingPlan plan = planRepository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingPlan", planId));
        assertCanReadPlan(plan, user);
        if (!plan.isActive()) {
            throw new BusinessRuleException("Cannot apply an archived teaching plan");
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
                        "Duplicate destination in the same request"
                ));
                continue;
            }
            TeachingAssignment ta = assignmentRepository.findById(target.getTeachingAssignmentId()).orElse(null);
            if (ta == null) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        target.getTeachingAssignmentId(),
                        "Assignment #" + target.getTeachingAssignmentId(),
                        target.getLessonDate(),
                        "Teaching assignment not found"
                ));
                continue;
            }
            accessPolicy.assertCanAccessTeachingAssignment(ta, user);

            String label = formatAssignmentLabel(ta);
            if (ta.getStatus() != TeachingAssignmentStatus.ACTIVE) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        ta.getId(), label, target.getLessonDate(), "Teaching assignment is INACTIVE"
                ));
                continue;
            }
            if (ta.getAcademicPeriod().getStatus() == AcademicPeriodStatus.CLOSED) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        ta.getId(), label, target.getLessonDate(), "Academic period is CLOSED"
                ));
                continue;
            }
            String dateProblem = checkDateValidity(ta, target.getLessonDate());
            if (dateProblem != null) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        ta.getId(), label, target.getLessonDate(), dateProblem
                ));
                continue;
            }
            if (journalRepository.existsByActiveScopeKey(pairKey)) {
                conflicts.add(new CopyLessonJournalPreviewResponse.ConflictTarget(
                        ta.getId(), label, target.getLessonDate(),
                        "An active lesson journal entry already exists on " + target.getLessonDate()
                ));
                continue;
            }
            eligible.add(new CopyLessonJournalPreviewResponse.EligibleTarget(ta.getId(), label, target.getLessonDate()));
        }

        boolean canApply = !eligible.isEmpty() && (request.isSkipConflicts() || conflicts.isEmpty());
        return new ApplyTeachingPlanPreviewResponse(
                plan.getId(),
                plan.getTitle(),
                true,
                false,
                canApply,
                eligible,
                conflicts
        );
    }

    @Transactional
    public ApplyTeachingPlanResultResponse applyPlanToJournals(
            Long planId,
            ApplyTeachingPlanRequest request,
            AuthenticatedUser user
    ) {
        ApplyTeachingPlanPreviewResponse preview = previewApply(planId, request, user);
        if (!request.isSkipConflicts() && !preview.conflicts().isEmpty()) {
            boolean hasDup = preview.conflicts().stream().anyMatch(c -> c.reason().contains("already exists"));
            String message = "Plan application blocked by " + preview.conflicts().size() + " conflict(s): "
                    + preview.conflicts().get(0).assignmentLabel() + " — " + preview.conflicts().get(0).reason();
            if (hasDup) {
                throw new DuplicateResourceException(message);
            }
            throw new BusinessRuleException(message);
        }
        if (preview.eligibleTargets().isEmpty()) {
            throw new BusinessRuleException("No eligible class destinations to apply this teaching plan");
        }

        TeachingPlan plan = planRepository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingPlan", planId));

        List<LessonJournalResponse> createdDrafts = new ArrayList<>();
        for (CopyLessonJournalPreviewResponse.EligibleTarget target : preview.eligibleTargets()) {
            LessonJournalRequest journalReq = new LessonJournalRequest();
            journalReq.setLessonDate(target.lessonDate());
            journalReq.setTeachingPeriods(plan.getEstimatedPeriods());
            journalReq.setTopic(plan.getTitle());
            journalReq.setContentSummary(plan.getContentOutline());
            journalReq.setMethodology(plan.getMethodology());
            journalReq.setHomework(plan.getHomework());
            journalReq.setBnccCodes(plan.getBnccCodes());
            // HARD INVARIANT: Applying a reusable plan ALWAYS creates DRAFT (never RECORDED)
            journalReq.setStatus(LessonJournalStatus.DRAFT);
            createdDrafts.add(lessonJournalService.createEntry(target.teachingAssignmentId(), journalReq, user));
        }

        return new ApplyTeachingPlanResultResponse(
                createdDrafts.size(),
                preview.conflicts().size(),
                true,
                false,
                createdDrafts,
                preview.conflicts()
        );
    }

    private void assertCanReadPlan(TeachingPlan plan, AuthenticatedUser user) {
        if (user.isManager() || plan.isSharedWithSchool()) {
            return;
        }
        Long currentTeacherId = accessPolicy.resolveCurrentTeacherIdOrNull(user);
        if (currentTeacherId == null || !Objects.equals(plan.getOwnerTeacherId(), currentTeacherId)) {
            throw new AccessDeniedException("You do not have access to this private teaching plan");
        }
    }

    private void assertCanMutatePlan(TeachingPlan plan, AuthenticatedUser user) {
        if (user.isManager()) {
            return;
        }
        Long currentTeacherId = accessPolicy.resolveCurrentTeacherIdOrNull(user);
        if (currentTeacherId == null || !Objects.equals(plan.getOwnerTeacherId(), currentTeacherId)) {
            throw new AccessDeniedException("Teachers can only edit or archive their own teaching plans");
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

        boolean hasOverride = eventsOnDate.stream()
                .filter(e -> e.getEventType() == SchoolCalendarEventType.MAKE_UP_SATURDAY
                        || e.getEventType() == SchoolCalendarEventType.INSTRUCTIONAL_DAY)
                .anyMatch(e -> (e.getClassroom() != null && e.getClassroom().getId().equals(classroomId))
                        || (e.getClassroom() == null && matchesSchool(e.getSchoolCode(), classroomSchool)));
        if (!hasOverride) {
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

    private Map<String, BnccSkill> loadSkillsMap() {
        return bnccSkillRepository.findAllByOrderByCodeAsc().stream()
                .collect(Collectors.toMap(s -> s.getCode().toUpperCase(Locale.ROOT), s -> s, (a, b) -> a));
    }

    private TeachingPlanResponse toPlanResponse(TeachingPlan plan, Map<String, BnccSkill> skillsByCode) {
        List<String> codes = parseCodes(plan.getBnccCodes());
        List<BnccSkillResponse> resolvedSkills = codes.stream()
                .map(code -> skillsByCode.get(code))
                .filter(Objects::nonNull)
                .map(this::toSkillResponse)
                .toList();

        return new TeachingPlanResponse(
                plan.getId(),
                plan.getSubject().getId(),
                plan.getSubject().getCode(),
                plan.getSubject().getName(),
                plan.getTitle(),
                plan.getGradeLevel(),
                plan.getEstimatedPeriods(),
                plan.getObjectives(),
                plan.getContentOutline(),
                plan.getMethodology(),
                plan.getResources(),
                plan.getHomework(),
                codes,
                resolvedSkills,
                plan.getOwnerTeacherId(),
                plan.isSharedWithSchool(),
                plan.isActive(),
                plan.getCreatedByEmail(),
                plan.getCreatedAt(),
                plan.getUpdatedAt()
        );
    }

    private BnccSkillResponse toSkillResponse(BnccSkill s) {
        return new BnccSkillResponse(
                s.getId(),
                s.getCode(),
                s.getKnowledgeArea(),
                s.getSubjectCode(),
                s.getGradeLevel(),
                s.getDescription(),
                s.isActive()
        );
    }

    private String normalizeCodesToCsv(List<String> rawCodes) {
        if (rawCodes == null || rawCodes.isEmpty()) {
            return null;
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String item : rawCodes) {
            if (item == null || item.isBlank()) {
                continue;
            }
            for (String part : item.split(",")) {
                String clean = part.trim().toUpperCase(Locale.ROOT);
                if (!clean.isEmpty()) {
                    normalized.add(clean);
                }
            }
        }
        return normalized.isEmpty() ? null : String.join(", ", normalized);
    }

    private List<String> parseCodes(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private String formatAssignmentLabel(TeachingAssignment ta) {
        Classroom c = ta.getClassroom();
        String schoolPrefix = c.getSchoolCode() != null && !c.getSchoolCode().isBlank() ? c.getSchoolCode() + " · " : "";
        return schoolPrefix + c.getGrade() + " " + c.getName() + " (" + c.getShift() + ", " + c.getSchoolYear()
                + ") — " + ta.getSubject().getName() + " (" + ta.getAcademicPeriod().getCode() + ")";
    }

    private boolean matchesSchool(String eventSchool, String classroomSchool) {
        String normEvent = normalizeCode(eventSchool);
        return normEvent == null || classroomSchool == null || normEvent.equalsIgnoreCase(classroomSchool);
    }

    private String normalizeCode(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeLower(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
