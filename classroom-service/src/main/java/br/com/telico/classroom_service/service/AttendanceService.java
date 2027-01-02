package br.com.telico.classroom_service.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import br.com.telico.classroom_service.dto.AttendanceSessionResponse;
import br.com.telico.classroom_service.dto.BulkDayAttendanceRequest;
import br.com.telico.classroom_service.dto.DailyAttendanceRequest;
import br.com.telico.classroom_service.dto.StudentAttendanceSummaryResponse;
import br.com.telico.classroom_service.dto.TermAttendanceGridResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AttendanceRecord;
import br.com.telico.classroom_service.model.AttendanceSession;
import br.com.telico.classroom_service.model.AttendanceStatus;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.DiaryClosureStatus;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.model.SchoolCalendarEvent;
import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.ClassDiaryClosureRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;

@Service
public class AttendanceService {

    public static final String DENOMINATOR_UNIT = "TEACHING_PERIODS";
    public static final String FORMULA_DESCRIPTION =
            "Attendance rate = ((recordedPeriods - unexcusedAbsentPeriods) / recordedPeriods) * 100; denominator counts recorded teaching periods.";

    private final AttendanceSessionRepository sessionRepository;
    private final TeachingAssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final SchoolCalendarEventRepository calendarEventRepository;
    private final ClassroomAccessPolicy accessPolicy;
    private final ClassDiaryClosureRepository diaryClosureRepository;
    private final BigDecimal minimumAttendancePercentage;
    private final MeterRegistry meterRegistry;

    public AttendanceService(
            AttendanceSessionRepository sessionRepository,
            TeachingAssignmentRepository assignmentRepository,
            EnrollmentRepository enrollmentRepository,
            SchoolCalendarEventRepository calendarEventRepository,
            ClassroomAccessPolicy accessPolicy,
            BigDecimal minimumAttendancePercentage
    ) {
        this(sessionRepository, assignmentRepository, enrollmentRepository, calendarEventRepository,
                accessPolicy, null, minimumAttendancePercentage, null);
    }

    public AttendanceService(
            AttendanceSessionRepository sessionRepository,
            TeachingAssignmentRepository assignmentRepository,
            EnrollmentRepository enrollmentRepository,
            SchoolCalendarEventRepository calendarEventRepository,
            ClassroomAccessPolicy accessPolicy,
            ClassDiaryClosureRepository diaryClosureRepository,
            BigDecimal minimumAttendancePercentage
    ) {
        this(sessionRepository, assignmentRepository, enrollmentRepository, calendarEventRepository,
                accessPolicy, diaryClosureRepository, minimumAttendancePercentage, null);
    }

    @Autowired
    public AttendanceService(
            AttendanceSessionRepository sessionRepository,
            TeachingAssignmentRepository assignmentRepository,
            EnrollmentRepository enrollmentRepository,
            SchoolCalendarEventRepository calendarEventRepository,
            ClassroomAccessPolicy accessPolicy,
            ClassDiaryClosureRepository diaryClosureRepository,
            @Value("${edutrack.attendance.minimum-percentage:75.00}") BigDecimal minimumAttendancePercentage,
            MeterRegistry meterRegistry
    ) {
        this.sessionRepository = sessionRepository;
        this.assignmentRepository = assignmentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.calendarEventRepository = calendarEventRepository;
        this.accessPolicy = accessPolicy;
        this.diaryClosureRepository = diaryClosureRepository;
        this.minimumAttendancePercentage = minimumAttendancePercentage.setScale(2, RoundingMode.HALF_UP);
        this.meterRegistry = meterRegistry;
        if (meterRegistry != null) {
            Counter.builder("edutrack_attendance_saved_total")
                    .description("Saved daily attendance sessions without personal identifiers")
                    .tag("outcome", "saved")
                    .register(meterRegistry);
        }
    }

    @Transactional
    public AttendanceSessionResponse saveDailyAttendance(
            Long assignmentId,
            DailyAttendanceRequest request,
            AuthenticatedUser user
    ) {
        TeachingAssignment assignment = requireWritableAssignment(assignmentId, user);
        validateDateForAssignment(assignment, request.getAttendanceDate());

        Set<Long> enrolledStudentIds = getActiveEnrolledStudentIds(assignment);
        Set<Long> seenStudents = new HashSet<>();
        for (DailyAttendanceRequest.StudentAttendanceEntry entry : request.getEntries()) {
            if (!seenStudents.add(entry.getStudentId())) {
                throw new BusinessRuleException(
                        "Duplicate attendance entry for studentId " + entry.getStudentId() + " on " + request.getAttendanceDate()
                );
            }
            if (!enrolledStudentIds.contains(entry.getStudentId())) {
                throw new BusinessRuleException(
                        "Student " + entry.getStudentId() + " is not actively enrolled in this classroom and period"
                );
            }
        }

        return upsertSession(
                assignment,
                request.getAttendanceDate(),
                request.getTeachingPeriods(),
                trimOrNull(request.getNotes()),
                request.getEntries(),
                user
        );
    }

    @Transactional
    public AttendanceSessionResponse bulkMarkDay(
            Long assignmentId,
            BulkDayAttendanceRequest request,
            AuthenticatedUser user
    ) {
        TeachingAssignment assignment = requireWritableAssignment(assignmentId, user);
        validateDateForAssignment(assignment, request.getAttendanceDate());

        List<Enrollment> activeEnrollments = enrollmentRepository.findFiltered(
                null,
                assignment.getClassroom().getId(),
                assignment.getAcademicPeriod().getId(),
                EnrollmentStatus.ACTIVE
        );
        if (activeEnrollments.isEmpty()) {
            throw new BusinessRuleException("No active enrolled students found for this classroom and academic period");
        }

        List<DailyAttendanceRequest.StudentAttendanceEntry> entries = new ArrayList<>();
        for (Enrollment enrollment : activeEnrollments) {
            DailyAttendanceRequest.StudentAttendanceEntry item = new DailyAttendanceRequest.StudentAttendanceEntry();
            item.setStudentId(enrollment.getStudentId());
            item.setStatus(request.getDefaultStatus());
            entries.add(item);
        }

        return upsertSession(
                assignment,
                request.getAttendanceDate(),
                request.getTeachingPeriods(),
                trimOrNull(request.getNotes()),
                entries,
                user
        );
    }

    @Transactional(readOnly = true)
    public AttendanceSessionResponse getDailyAttendance(
            Long assignmentId,
            LocalDate attendanceDate,
            AuthenticatedUser user
    ) {
        TeachingAssignment assignment = requireReadableAssignment(assignmentId, user);
        AttendanceSession session = sessionRepository
                .findByTeachingAssignmentIdAndAttendanceDate(assignment.getId(), attendanceDate)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No attendance recorded for assignment " + assignmentId + " on " + attendanceDate));
        return toSessionResponse(session);
    }

    @Transactional(readOnly = true)
    public TermAttendanceGridResponse getTermGrid(Long assignmentId, AuthenticatedUser user) {
        TeachingAssignment assignment = requireReadableAssignment(assignmentId, user);
        List<AttendanceSession> sessions = sessionRepository.findByAssignmentWithRecords(assignment.getId());

        List<Enrollment> activeRoster = enrollmentRepository.findFiltered(
                null,
                assignment.getClassroom().getId(),
                assignment.getAcademicPeriod().getId(),
                EnrollmentStatus.ACTIVE
        );

        Set<Long> orderedStudentIds = new LinkedHashSet<>();
        activeRoster.stream()
                .map(Enrollment::getStudentId)
                .sorted()
                .forEach(orderedStudentIds::add);
        for (AttendanceSession session : sessions) {
            for (AttendanceRecord record : session.getRecords()) {
                orderedStudentIds.add(record.getStudentId());
            }
        }

        List<TermAttendanceGridResponse.DateColumn> dateColumns = new ArrayList<>();
        int totalClassPeriods = 0;
        for (AttendanceSession session : sessions) {
            totalClassPeriods += session.getTeachingPeriods();
            int[] counts = countStatuses(session.getRecords());
            dateColumns.add(new TermAttendanceGridResponse.DateColumn(
                    session.getId(),
                    session.getAttendanceDate(),
                    session.getTeachingPeriods(),
                    session.getNotes(),
                    counts[0],
                    counts[1],
                    counts[2],
                    counts[3]
            ));
        }

        List<TermAttendanceGridResponse.StudentRow> studentRows = new ArrayList<>();
        for (Long studentId : orderedStudentIds) {
            Map<String, TermAttendanceGridResponse.CellValue> byDate = new LinkedHashMap<>();
            int recorded = 0;
            int present = 0;
            int absent = 0;
            int excused = 0;
            int late = 0;

            for (AttendanceSession session : sessions) {
                AttendanceRecord matched = session.getRecords().stream()
                        .filter(r -> r.getStudentId().equals(studentId))
                        .findFirst()
                        .orElse(null);
                if (matched != null) {
                    int p = session.getTeachingPeriods();
                    recorded += p;
                    switch (matched.getStatus()) {
                        case PRESENT -> present += p;
                        case ABSENT -> absent += p;
                        case EXCUSED -> excused += p;
                        case LATE -> late += p;
                    }
                    byDate.put(
                            session.getAttendanceDate().toString(),
                            new TermAttendanceGridResponse.CellValue(matched.getStatus(), matched.getJustification())
                    );
                }
            }

            BigDecimal percentage = computeAttendancePercentage(recorded, absent);
            boolean below = percentage != null && percentage.compareTo(minimumAttendancePercentage) < 0;
            String reason = below
                    ? "Attendance " + percentage + "% is below minimum " + minimumAttendancePercentage
                    + "% (" + absent + " unexcused missed period(s) out of " + recorded + " recorded)"
                    : null;

            studentRows.add(new TermAttendanceGridResponse.StudentRow(
                    studentId,
                    recorded,
                    present,
                    absent,
                    excused,
                    late,
                    percentage,
                    below,
                    reason,
                    byDate
            ));
        }

        Classroom cls = assignment.getClassroom();
        AcademicPeriod period = assignment.getAcademicPeriod();
        return new TermAttendanceGridResponse(
                assignment.getId(),
                cls.getId(),
                formatClassroomLabel(cls),
                cls.getSchoolCode(),
                assignment.getSubject().getId(),
                assignment.getSubject().getName() + " (" + assignment.getSubject().getCode() + ")",
                period.getId(),
                period.getCode(),
                period.getStartDate(),
                period.getEndDate(),
                minimumAttendancePercentage,
                DENOMINATOR_UNIT,
                FORMULA_DESCRIPTION,
                sessions.size(),
                totalClassPeriods,
                dateColumns,
                studentRows
        );
    }

    @Transactional(readOnly = true)
    public StudentAttendanceSummaryResponse getStudentSummary(
            Long studentId,
            Long academicPeriodId,
            AuthenticatedUser user
    ) {
        accessPolicy.assertCanReadStudentEnrollments(studentId, user);
        List<AttendanceSession> sessions = sessionRepository.findByStudentIdWithRecords(studentId, academicPeriodId);

        Map<Long, List<AttendanceSession>> byAssignment = new LinkedHashMap<>();
        for (AttendanceSession session : sessions) {
            byAssignment
                    .computeIfAbsent(session.getTeachingAssignment().getId(), k -> new ArrayList<>())
                    .add(session);
        }

        List<StudentAttendanceSummaryResponse.SubjectAttendanceItem> items = new ArrayList<>();
        for (List<AttendanceSession> assignmentSessions : byAssignment.values()) {
            TeachingAssignment ta = assignmentSessions.get(0).getTeachingAssignment();
            int recorded = 0;
            int present = 0;
            int absent = 0;
            int excused = 0;
            int late = 0;

            for (AttendanceSession session : assignmentSessions) {
                AttendanceRecord matched = session.getRecords().stream()
                        .filter(r -> r.getStudentId().equals(studentId))
                        .findFirst()
                        .orElse(null);
                if (matched != null) {
                    int p = session.getTeachingPeriods();
                    recorded += p;
                    switch (matched.getStatus()) {
                        case PRESENT -> present += p;
                        case ABSENT -> absent += p;
                        case EXCUSED -> excused += p;
                        case LATE -> late += p;
                    }
                }
            }

            BigDecimal pct = computeAttendancePercentage(recorded, absent);
            boolean below = pct != null && pct.compareTo(minimumAttendancePercentage) < 0;
            String reason = below
                    ? "Attendance " + pct + "% is below minimum " + minimumAttendancePercentage + "%"
                    : null;

            items.add(new StudentAttendanceSummaryResponse.SubjectAttendanceItem(
                    ta.getId(),
                    ta.getClassroom().getId(),
                    formatClassroomLabel(ta.getClassroom()),
                    ta.getSubject().getId(),
                    ta.getSubject().getName(),
                    ta.getSubject().getCode(),
                    ta.getAcademicPeriod().getId(),
                    ta.getAcademicPeriod().getCode(),
                    recorded,
                    present,
                    absent,
                    excused,
                    late,
                    pct,
                    below,
                    reason
            ));
        }

        return new StudentAttendanceSummaryResponse(
                studentId,
                academicPeriodId,
                minimumAttendancePercentage,
                DENOMINATOR_UNIT,
                FORMULA_DESCRIPTION,
                items
        );
    }

    private AttendanceSessionResponse upsertSession(
            TeachingAssignment assignment,
            LocalDate attendanceDate,
            Integer teachingPeriods,
            String notes,
            List<DailyAttendanceRequest.StudentAttendanceEntry> entries,
            AuthenticatedUser user
    ) {
        Instant now = Instant.now();
        AttendanceSession session = sessionRepository
                .findByTeachingAssignmentIdAndAttendanceDate(assignment.getId(), attendanceDate)
                .orElseGet(() -> {
                    AttendanceSession created = new AttendanceSession();
                    created.setTeachingAssignment(assignment);
                    created.setAttendanceDate(attendanceDate);
                    created.setSessionScopeKey(AttendanceSession.buildScopeKey(assignment.getId(), attendanceDate));
                    created.setCreatedAt(now);
                    return created;
                });

        session.setTeachingPeriods(teachingPeriods);
        session.setNotes(notes);
        session.setRecordedByUserId(user != null ? user.userId() : null);
        session.setRecordedByEmail(user != null ? user.email() : null);
        session.setRecordedByRole(user != null ? user.role() : null);
        session.setUpdatedAt(now);

        Map<Long, AttendanceRecord> existingByStudent = session.getRecords().stream()
                .collect(Collectors.toMap(AttendanceRecord::getStudentId, r -> r));
        Set<Long> incomingIds = new HashSet<>();

        for (DailyAttendanceRequest.StudentAttendanceEntry entry : entries) {
            incomingIds.add(entry.getStudentId());
            AttendanceRecord record = existingByStudent.get(entry.getStudentId());
            if (record == null) {
                record = new AttendanceRecord();
                record.setSession(session);
                record.setStudentId(entry.getStudentId());
                session.getRecords().add(record);
            }
            record.setStatus(entry.getStatus());
            record.setJustification(trimOrNull(entry.getJustification()));
            record.setUpdatedAt(now);
        }

        session.getRecords().removeIf(r -> !incomingIds.contains(r.getStudentId()));
        AttendanceSession saved = sessionRepository.saveAndFlush(session);
        if (meterRegistry != null) {
            Counter.builder("edutrack_attendance_saved_total")
                    .description("Saved daily attendance sessions without personal identifiers")
                    .tag("outcome", "saved")
                    .register(meterRegistry)
                    .increment();
        }
        return toSessionResponse(saved);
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
            throw new BusinessRuleException("Cannot record attendance on an INACTIVE teaching assignment");
        }
        if (assignment.getAcademicPeriod().getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot record or modify attendance in a CLOSED academic period");
        }
        if (diaryClosureRepository != null) {
            diaryClosureRepository.findByTeachingAssignmentId(assignment.getId()).ifPresent(closure -> {
                if (closure.getStatus() == DiaryClosureStatus.CLOSED) {
                    throw new BusinessRuleException("Class diary is CLOSED — ask a school manager to reopen before editing attendance");
                }
                if (closure.getStatus() == DiaryClosureStatus.SUBMITTED && user != null && !user.isManager()) {
                    throw new BusinessRuleException("Class diary is SUBMITTED for closure — ask a school manager to reopen before editing attendance");
                }
            });
        }
        return assignment;
    }

    private void validateDateForAssignment(TeachingAssignment assignment, LocalDate attendanceDate) {
        AcademicPeriod period = assignment.getAcademicPeriod();
        if (attendanceDate.isBefore(period.getStartDate()) || attendanceDate.isAfter(period.getEndDate())) {
            throw new BusinessRuleException(
                    "Attendance date " + attendanceDate + " must be within academic period range ["
                            + period.getStartDate() + " to " + period.getEndDate() + "]"
            );
        }

        String classroomSchool = normalizeCode(assignment.getClassroom().getSchoolCode());
        Long classroomId = assignment.getClassroom().getId();
        List<SchoolCalendarEvent> eventsOnDate = calendarEventRepository.findAllByOrderByEventDateAscIdAsc().stream()
                .filter(SchoolCalendarEvent::isActive)
                .filter(e -> e.getAcademicPeriod().getId().equals(period.getId()))
                .filter(e -> e.getEventDate().equals(attendanceDate))
                .toList();

        boolean hasInstructionalOverride = eventsOnDate.stream()
                .filter(e -> e.getEventType() == SchoolCalendarEventType.MAKE_UP_SATURDAY
                        || e.getEventType() == SchoolCalendarEventType.INSTRUCTIONAL_DAY)
                .anyMatch(e -> (e.getClassroom() != null && e.getClassroom().getId().equals(classroomId))
                        || (e.getClassroom() == null && matchesSchool(e.getSchoolCode(), classroomSchool)));

        if (!hasInstructionalOverride) {
            SchoolCalendarEvent blockingHoliday = eventsOnDate.stream()
                    .filter(e -> e.getClassroom() == null)
                    .filter(e -> e.getEventType() == SchoolCalendarEventType.HOLIDAY
                            || e.getEventType() == SchoolCalendarEventType.RECESS)
                    .filter(e -> matchesSchool(e.getSchoolCode(), classroomSchool))
                    .findFirst()
                    .orElse(null);
            if (blockingHoliday != null) {
                throw new BusinessRuleException(
                        "Cannot record attendance on " + attendanceDate + ": active school-wide "
                                + blockingHoliday.getEventType() + " (" + blockingHoliday.getTitle() + ")"
                );
            }
        }
    }

    private Set<Long> getActiveEnrolledStudentIds(TeachingAssignment assignment) {
        return enrollmentRepository.findFiltered(
                        null,
                        assignment.getClassroom().getId(),
                        assignment.getAcademicPeriod().getId(),
                        EnrollmentStatus.ACTIVE
                ).stream()
                .map(Enrollment::getStudentId)
                .collect(Collectors.toSet());
    }

    private BigDecimal computeAttendancePercentage(int recordedPeriods, int unexcusedAbsentPeriods) {
        if (recordedPeriods <= 0) {
            return null;
        }
        int attended = Math.max(0, recordedPeriods - unexcusedAbsentPeriods);
        return BigDecimal.valueOf(attended)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(recordedPeriods), 2, RoundingMode.HALF_UP);
    }

    private int[] countStatuses(List<AttendanceRecord> records) {
        int present = 0;
        int absent = 0;
        int excused = 0;
        int late = 0;
        for (AttendanceRecord r : records) {
            switch (r.getStatus()) {
                case PRESENT -> present++;
                case ABSENT -> absent++;
                case EXCUSED -> excused++;
                case LATE -> late++;
            }
        }
        return new int[] { present, absent, excused, late };
    }

    private AttendanceSessionResponse toSessionResponse(AttendanceSession session) {
        TeachingAssignment ta = session.getTeachingAssignment();
        List<AttendanceRecord> sortedRecords = session.getRecords().stream()
                .sorted(Comparator.comparing(AttendanceRecord::getStudentId))
                .toList();
        int[] counts = countStatuses(sortedRecords);
        List<AttendanceSessionResponse.EntryItem> items = sortedRecords.stream()
                .map(r -> new AttendanceSessionResponse.EntryItem(r.getStudentId(), r.getStatus(), r.getJustification()))
                .toList();
        return new AttendanceSessionResponse(
                session.getId(),
                ta.getId(),
                ta.getClassroom().getId(),
                ta.getSubject().getId(),
                ta.getAcademicPeriod().getId(),
                session.getAttendanceDate(),
                session.getTeachingPeriods(),
                session.getNotes(),
                counts[0],
                counts[1],
                counts[2],
                counts[3],
                session.getRecordedByEmail(),
                session.getRecordedByRole(),
                session.getUpdatedAt(),
                items
        );
    }

    private boolean matchesSchool(String eventSchool, String classroomSchool) {
        String normEvent = normalizeCode(eventSchool);
        return normEvent == null || classroomSchool == null || normEvent.equalsIgnoreCase(classroomSchool);
    }

    private String formatClassroomLabel(Classroom classroom) {
        String schoolPrefix = classroom.getSchoolCode() != null && !classroom.getSchoolCode().isBlank()
                ? classroom.getSchoolCode() + " · "
                : "";
        return schoolPrefix + classroom.getGrade() + " " + classroom.getName()
                + " (" + classroom.getShift() + ", " + classroom.getSchoolYear() + ")";
    }

    private String normalizeCode(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase();
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
