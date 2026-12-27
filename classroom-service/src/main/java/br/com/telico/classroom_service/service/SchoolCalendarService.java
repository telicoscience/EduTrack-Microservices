package br.com.telico.classroom_service.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.BatchMakeUpPreviewResponse;
import br.com.telico.classroom_service.dto.BatchMakeUpRequest;
import br.com.telico.classroom_service.dto.BatchMakeUpResultResponse;
import br.com.telico.classroom_service.dto.CalendarEventRequest;
import br.com.telico.classroom_service.dto.CalendarEventResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.SchoolCalendarEvent;
import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;

@Service
public class SchoolCalendarService {

    private final SchoolCalendarEventRepository calendarEventRepository;
    private final AcademicPeriodRepository academicPeriodRepository;
    private final ClassroomRepository classroomRepository;

    public SchoolCalendarService(
            SchoolCalendarEventRepository calendarEventRepository,
            AcademicPeriodRepository academicPeriodRepository,
            ClassroomRepository classroomRepository
    ) {
        this.calendarEventRepository = calendarEventRepository;
        this.academicPeriodRepository = academicPeriodRepository;
        this.classroomRepository = classroomRepository;
    }

    @Transactional(readOnly = true)
    public List<CalendarEventResponse> listEvents(
            Long academicPeriodId,
            Long classroomId,
            String schoolCode,
            LocalDate fromDate,
            LocalDate toDate,
            boolean includeInactive
    ) {
        String normalizedFilterSchool = normalizeCode(schoolCode);
        String classroomSchoolCode = null;
        if (classroomId != null) {
            Classroom target = classroomRepository.findById(classroomId)
                    .orElseThrow(() -> new ResourceNotFoundException("Classroom not found with id: " + classroomId));
            classroomSchoolCode = normalizeCode(target.getSchoolCode());
        }

        final String resolvedClassroomSchool = classroomSchoolCode;
        return calendarEventRepository.findAllByOrderByEventDateAscIdAsc().stream()
                .filter(event -> includeInactive || event.isActive())
                .filter(event -> academicPeriodId == null || event.getAcademicPeriod().getId().equals(academicPeriodId))
                .filter(event -> fromDate == null || !event.getEventDate().isBefore(fromDate))
                .filter(event -> toDate == null || !event.getEventDate().isAfter(toDate))
                .filter(event -> normalizedFilterSchool == null
                        || event.getSchoolCode() == null
                        || normalizedFilterSchool.equalsIgnoreCase(event.getSchoolCode()))
                .filter(event -> {
                    if (classroomId == null) {
                        return true;
                    }
                    if (event.getClassroom() != null) {
                        return event.getClassroom().getId().equals(classroomId);
                    }
                    // Inherit school-wide events matching this classroom's school (or global events)
                    return event.getSchoolCode() == null
                            || resolvedClassroomSchool == null
                            || event.getSchoolCode().equalsIgnoreCase(resolvedClassroomSchool);
                })
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CalendarEventResponse getById(Long id) {
        SchoolCalendarEvent event = calendarEventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Calendar event not found with id: " + id));
        return toResponse(event);
    }

    @Transactional
    public CalendarEventResponse createEvent(CalendarEventRequest request) {
        AcademicPeriod period = requireEditablePeriod(request.getAcademicPeriodId());
        validateDateAndType(
                period,
                request.getEventDate(),
                request.getEventType(),
                request.getTeachingPeriods(),
                request.getReferenceWeekday(),
                request.getReplacesDate()
        );

        Classroom classroom = null;
        String resolvedSchoolCode = normalizeCode(request.getSchoolCode());
        if (request.getClassroomId() != null) {
            classroom = classroomRepository.findById(request.getClassroomId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Classroom not found with id: " + request.getClassroomId()));
            validateClassroomCompatibleWithPeriod(classroom, period);
            String clsSchool = normalizeCode(classroom.getSchoolCode());
            if (resolvedSchoolCode != null && clsSchool != null && !resolvedSchoolCode.equals(clsSchool)) {
                throw new BusinessRuleException(
                        "Provided schoolCode does not match classroom schoolCode (" + clsSchool + ")");
            }
            resolvedSchoolCode = clsSchool != null ? clsSchool : normalizeCode(period.getSchoolCode());
        } else if (resolvedSchoolCode == null) {
            resolvedSchoolCode = normalizeCode(period.getSchoolCode());
        } else if (normalizeCode(period.getSchoolCode()) != null
                && !resolvedSchoolCode.equals(normalizeCode(period.getSchoolCode()))) {
            throw new BusinessRuleException(
                    "School code " + resolvedSchoolCode + " does not match academic period school " + period.getSchoolCode());
        }

        String scopeKey = SchoolCalendarEvent.buildActiveScopeKey(
                period.getId(),
                classroom != null ? classroom.getId() : null,
                resolvedSchoolCode,
                request.getEventDate(),
                request.getEventType()
        );
        if (calendarEventRepository.existsByActiveScopeKey(scopeKey)) {
            throw new DuplicateResourceException(
                    "An active " + request.getEventType() + " event already exists for this scope on " + request.getEventDate());
        }

        String replacesKey = SchoolCalendarEvent.buildActiveReplacesKey(
                period.getId(),
                classroom != null ? classroom.getId() : null,
                resolvedSchoolCode,
                request.getReplacesDate()
        );
        if (replacesKey != null && calendarEventRepository.existsByActiveReplacesKey(replacesKey)) {
            throw new DuplicateResourceException(
                    "An active make-up event replacing " + request.getReplacesDate() + " already exists for this scope");
        }

        SchoolCalendarEvent event = buildEvent(
                period,
                classroom,
                resolvedSchoolCode,
                request.getEventDate(),
                request.getEventType(),
                request.getTitle().trim(),
                trimOrNull(request.getDescription()),
                request.getTeachingPeriods(),
                request.getReferenceWeekday(),
                request.getReplacesDate(),
                scopeKey,
                replacesKey
        );
        return toResponse(calendarEventRepository.save(event));
    }

    @Transactional(readOnly = true)
    public BatchMakeUpPreviewResponse previewBatchMakeUp(BatchMakeUpRequest request) {
        AcademicPeriod period = requireEditablePeriod(request.getAcademicPeriodId());
        SchoolCalendarEventType eventType = request.getEventType() != null
                ? request.getEventType()
                : SchoolCalendarEventType.MAKE_UP_SATURDAY;
        if (eventType != SchoolCalendarEventType.MAKE_UP_SATURDAY
                && eventType != SchoolCalendarEventType.INSTRUCTIONAL_DAY) {
            throw new BusinessRuleException(
                    "Batch make-up scheduling only supports MAKE_UP_SATURDAY or INSTRUCTIONAL_DAY event types");
        }
        validateDateAndType(
                period,
                request.getEventDate(),
                eventType,
                request.getTeachingPeriods(),
                request.getReferenceWeekday(),
                request.getReplacesDate()
        );

        List<SchoolCalendarEvent> periodEvents = calendarEventRepository.findAllByOrderByEventDateAscIdAsc().stream()
                .filter(SchoolCalendarEvent::isActive)
                .filter(e -> e.getAcademicPeriod().getId().equals(period.getId()))
                .filter(e -> e.getEventDate().equals(request.getEventDate()))
                .toList();

        Set<Long> uniqueIds = new LinkedHashSet<>(request.getClassroomIds());
        List<BatchMakeUpPreviewResponse.TargetItem> eligible = new ArrayList<>();
        List<BatchMakeUpPreviewResponse.ConflictItem> conflicts = new ArrayList<>();

        for (Long classroomId : uniqueIds) {
            if (classroomId == null) {
                conflicts.add(new BatchMakeUpPreviewResponse.ConflictItem(null, "Invalid selection", "Classroom ID cannot be null"));
                continue;
            }
            Classroom classroom = classroomRepository.findById(classroomId).orElse(null);
            if (classroom == null) {
                conflicts.add(new BatchMakeUpPreviewResponse.ConflictItem(
                        classroomId, "Classroom #" + classroomId, "Classroom not found"));
                continue;
            }
            String label = formatClassroomLabel(classroom);
            String compatibilityError = checkClassroomCompatibility(classroom, period);
            if (compatibilityError != null) {
                conflicts.add(new BatchMakeUpPreviewResponse.ConflictItem(classroomId, label, compatibilityError));
                continue;
            }

            String clsSchool = normalizeCode(classroom.getSchoolCode());
            String resolvedSchool = clsSchool != null ? clsSchool : normalizeCode(period.getSchoolCode());
            String scopeKey = SchoolCalendarEvent.buildActiveScopeKey(
                    period.getId(), classroom.getId(), resolvedSchool, request.getEventDate(), eventType);

            if (calendarEventRepository.existsByActiveScopeKey(scopeKey)) {
                conflicts.add(new BatchMakeUpPreviewResponse.ConflictItem(
                        classroomId,
                        label,
                        "Already has an active " + eventType + " event on " + request.getEventDate()));
                continue;
            }

            String replacesKey = SchoolCalendarEvent.buildActiveReplacesKey(
                    period.getId(), classroom.getId(), resolvedSchool, request.getReplacesDate());
            if (replacesKey != null && calendarEventRepository.existsByActiveReplacesKey(replacesKey)) {
                conflicts.add(new BatchMakeUpPreviewResponse.ConflictItem(
                        classroomId,
                        label,
                        "Already has an active make-up event replacing " + request.getReplacesDate()));
                continue;
            }

            SchoolCalendarEvent blockingNonInstructional = periodEvents.stream()
                    .filter(e -> e.getClassroom() == null)
                    .filter(e -> e.getEventType() == SchoolCalendarEventType.HOLIDAY
                            || e.getEventType() == SchoolCalendarEventType.RECESS)
                    .filter(e -> e.getSchoolCode() == null
                            || resolvedSchool == null
                            || e.getSchoolCode().equalsIgnoreCase(resolvedSchool))
                    .findFirst()
                    .orElse(null);
            if (blockingNonInstructional != null) {
                conflicts.add(new BatchMakeUpPreviewResponse.ConflictItem(
                        classroomId,
                        label,
                        "Date conflicts with active school-wide " + blockingNonInstructional.getEventType()
                                + " (" + blockingNonInstructional.getTitle() + ")"));
                continue;
            }

            eligible.add(new BatchMakeUpPreviewResponse.TargetItem(
                    classroom.getId(),
                    resolvedSchool,
                    label,
                    classroom.getShift(),
                    classroom.getSchoolYear()
            ));
        }

        boolean canApply = !eligible.isEmpty() && (request.isSkipConflicts() || conflicts.isEmpty());
        return new BatchMakeUpPreviewResponse(
                period.getId(),
                period.getName() + " (" + period.getCode() + ")",
                request.getEventDate(),
                eventType,
                request.getTitle().trim(),
                request.getTeachingPeriods(),
                request.getReferenceWeekday(),
                request.getReplacesDate(),
                false,
                false,
                canApply,
                eligible,
                conflicts
        );
    }

    @Transactional
    public BatchMakeUpResultResponse applyBatchMakeUp(BatchMakeUpRequest request) {
        BatchMakeUpPreviewResponse preview = previewBatchMakeUp(request);

        if (!request.isSkipConflicts() && !preview.conflicts().isEmpty()) {
            boolean hasDuplicate = preview.conflicts().stream()
                    .anyMatch(c -> c.reason().startsWith("Already has") || c.reason().startsWith("Date conflicts"));
            String message = "Batch make-up scheduling blocked by " + preview.conflicts().size()
                    + " conflict(s): " + preview.conflicts().get(0).classroomLabel() + " — "
                    + preview.conflicts().get(0).reason();
            if (hasDuplicate) {
                throw new DuplicateResourceException(message);
            }
            throw new BusinessRuleException(message);
        }

        if (preview.eligibleTargets().isEmpty()) {
            throw new BusinessRuleException("No eligible classrooms available to schedule make-up classes");
        }

        AcademicPeriod period = requireEditablePeriod(request.getAcademicPeriodId());
        SchoolCalendarEventType eventType = preview.eventType();
        String title = request.getTitle().trim();
        String description = trimOrNull(request.getDescription());

        List<CalendarEventResponse> created = new ArrayList<>();
        for (BatchMakeUpPreviewResponse.TargetItem target : preview.eligibleTargets()) {
            Classroom classroom = classroomRepository.findById(target.classroomId())
                    .orElseThrow(() -> new ResourceNotFoundException("Classroom not found with id: " + target.classroomId()));
            String scopeKey = SchoolCalendarEvent.buildActiveScopeKey(
                    period.getId(), classroom.getId(), target.schoolCode(), request.getEventDate(), eventType);
            String replacesKey = SchoolCalendarEvent.buildActiveReplacesKey(
                    period.getId(), classroom.getId(), target.schoolCode(), request.getReplacesDate());
            SchoolCalendarEvent event = buildEvent(
                    period,
                    classroom,
                    target.schoolCode(),
                    request.getEventDate(),
                    eventType,
                    title,
                    description,
                    request.getTeachingPeriods(),
                    request.getReferenceWeekday(),
                    request.getReplacesDate(),
                    scopeKey,
                    replacesKey
            );
            created.add(toResponse(calendarEventRepository.save(event)));
        }

        return new BatchMakeUpResultResponse(
                created.size(),
                preview.conflicts().size(),
                false,
                false,
                created,
                preview.conflicts()
        );
    }

    @Transactional
    public CalendarEventResponse cancelEvent(Long id) {
        SchoolCalendarEvent event = calendarEventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Calendar event not found with id: " + id));
        if (event.getAcademicPeriod().getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot cancel calendar events in a CLOSED academic period");
        }
        if (!event.isActive()) {
            throw new BusinessRuleException("Calendar event is already cancelled");
        }
        event.setActive(false);
        event.setActiveScopeKey(null);
        event.setActiveReplacesKey(null);
        event.setUpdatedAt(Instant.now());
        return toResponse(calendarEventRepository.save(event));
    }

    private AcademicPeriod requireEditablePeriod(Long academicPeriodId) {
        AcademicPeriod period = academicPeriodRepository.findById(academicPeriodId)
                .orElseThrow(() -> new ResourceNotFoundException("Academic period not found with id: " + academicPeriodId));
        if (period.getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot modify calendar events in a CLOSED academic period");
        }
        return period;
    }

    private void validateDateAndType(
            AcademicPeriod period,
            LocalDate eventDate,
            SchoolCalendarEventType eventType,
            Integer teachingPeriods,
            DayOfWeek referenceWeekday,
            LocalDate replacesDate
    ) {
        if (eventDate.isBefore(period.getStartDate()) || eventDate.isAfter(period.getEndDate())) {
            throw new BusinessRuleException(
                    "Event date " + eventDate + " must be within academic period range ["
                            + period.getStartDate() + " to " + period.getEndDate() + "]");
        }
        if (eventType == SchoolCalendarEventType.MAKE_UP_SATURDAY) {
            if (eventDate.getDayOfWeek() != DayOfWeek.SATURDAY) {
                throw new BusinessRuleException(
                        "MAKE_UP_SATURDAY events must fall on a Saturday (use INSTRUCTIONAL_DAY for weekday make-up classes)");
            }
            if (teachingPeriods == null || teachingPeriods < 1) {
                throw new BusinessRuleException("MAKE_UP_SATURDAY events require at least 1 teaching period");
            }
        } else if (eventType == SchoolCalendarEventType.INSTRUCTIONAL_DAY) {
            if (teachingPeriods == null || teachingPeriods < 1) {
                throw new BusinessRuleException("INSTRUCTIONAL_DAY events require at least 1 teaching period");
            }
        } else if (eventType == SchoolCalendarEventType.HOLIDAY || eventType == SchoolCalendarEventType.RECESS) {
            if (teachingPeriods != null && teachingPeriods > 0) {
                throw new BusinessRuleException(eventType + " events must have 0 teaching periods");
            }
            if (referenceWeekday != null || replacesDate != null) {
                throw new BusinessRuleException(eventType + " events cannot specify referenceWeekday or replacesDate");
            }
        }
        if (replacesDate != null) {
            if (replacesDate.equals(eventDate)) {
                throw new BusinessRuleException("replacesDate must be different from eventDate");
            }
            if (replacesDate.isBefore(period.getStartDate()) || replacesDate.isAfter(period.getEndDate())) {
                throw new BusinessRuleException(
                        "replacesDate " + replacesDate + " must be within academic period range ["
                                + period.getStartDate() + " to " + period.getEndDate() + "]");
            }
        }
    }

    private void validateClassroomCompatibleWithPeriod(Classroom classroom, AcademicPeriod period) {
        String error = checkClassroomCompatibility(classroom, period);
        if (error != null) {
            throw new BusinessRuleException(error);
        }
    }

    private String checkClassroomCompatibility(Classroom classroom, AcademicPeriod period) {
        if (classroom.getSchoolYear() != null
                && period.getSchoolYear() != null
                && !Objects.equals(classroom.getSchoolYear(), period.getSchoolYear())) {
            return "Classroom school year (" + classroom.getSchoolYear()
                    + ") does not match period year (" + period.getSchoolYear() + ")";
        }
        String clsSchool = normalizeCode(classroom.getSchoolCode());
        String periodSchool = normalizeCode(period.getSchoolCode());
        if (clsSchool != null && periodSchool != null && !clsSchool.equals(periodSchool)) {
            return "Classroom school (" + clsSchool + ") does not match academic period school (" + periodSchool + ")";
        }
        return null;
    }

    private SchoolCalendarEvent buildEvent(
            AcademicPeriod period,
            Classroom classroom,
            String schoolCode,
            LocalDate eventDate,
            SchoolCalendarEventType eventType,
            String title,
            String description,
            Integer teachingPeriods,
            DayOfWeek referenceWeekday,
            LocalDate replacesDate,
            String scopeKey,
            String replacesKey
    ) {
        Instant now = Instant.now();
        SchoolCalendarEvent event = new SchoolCalendarEvent();
        event.setAcademicPeriod(period);
        event.setClassroom(classroom);
        event.setSchoolCode(schoolCode);
        event.setEventDate(eventDate);
        event.setEventType(eventType);
        event.setTitle(title);
        event.setDescription(description);
        event.setTeachingPeriods(teachingPeriods);
        event.setReferenceWeekday(referenceWeekday);
        event.setReplacesDate(replacesDate);
        event.setActive(true);
        event.setActiveScopeKey(scopeKey);
        event.setActiveReplacesKey(replacesKey);
        event.setCreatedAt(now);
        event.setUpdatedAt(now);
        return event;
    }

    private CalendarEventResponse toResponse(SchoolCalendarEvent event) {
        Classroom classroom = event.getClassroom();
        return new CalendarEventResponse(
                event.getId(),
                event.getAcademicPeriod().getId(),
                event.getAcademicPeriod().getCode(),
                event.getAcademicPeriod().getName(),
                classroom != null ? classroom.getId() : null,
                classroom != null ? formatClassroomLabel(classroom) : "School-wide",
                event.getSchoolCode(),
                classroom != null ? "CLASSROOM" : "SCHOOL_WIDE",
                event.getEventDate(),
                event.getEventType(),
                event.getTitle(),
                event.getDescription(),
                event.getTeachingPeriods(),
                event.getReferenceWeekday(),
                event.getReplacesDate(),
                event.isActive(),
                false,
                false,
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }

    private String formatClassroomLabel(Classroom classroom) {
        String schoolPrefix = classroom.getSchoolCode() != null && !classroom.getSchoolCode().isBlank()
                ? classroom.getSchoolCode() + " · "
                : "";
        return schoolPrefix + classroom.getGrade() + " " + classroom.getName()
                + " (" + classroom.getShift() + ", " + classroom.getSchoolYear() + ")";
    }

    private String normalizeCode(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase();
    }

    private String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
