package br.com.telico.classroom_service.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.DiaryClosureStatusResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AttendanceRecord;
import br.com.telico.classroom_service.model.AttendanceSession;
import br.com.telico.classroom_service.model.AttendanceStatus;
import br.com.telico.classroom_service.model.ClassDiaryClosure;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.DiaryClosureStatus;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.model.LessonJournalEntry;
import br.com.telico.classroom_service.model.LessonJournalStatus;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.ClassDiaryClosureRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.LessonJournalRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;

@Service
public class DiaryClosureService {

    private final ClassDiaryClosureRepository closureRepository;
    private final TeachingAssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final LessonJournalRepository journalRepository;
    private final ClassroomAccessPolicy accessPolicy;
    private final BigDecimal minimumAttendancePercentage;

    public DiaryClosureService(
            ClassDiaryClosureRepository closureRepository,
            TeachingAssignmentRepository assignmentRepository,
            EnrollmentRepository enrollmentRepository,
            AttendanceSessionRepository attendanceSessionRepository,
            LessonJournalRepository journalRepository,
            ClassroomAccessPolicy accessPolicy,
            @Value("${edutrack.attendance.minimum-percentage:75.00}") BigDecimal minimumAttendancePercentage
    ) {
        this.closureRepository = closureRepository;
        this.assignmentRepository = assignmentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.attendanceSessionRepository = attendanceSessionRepository;
        this.journalRepository = journalRepository;
        this.accessPolicy = accessPolicy;
        this.minimumAttendancePercentage = minimumAttendancePercentage.setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional(readOnly = true)
    public DiaryClosureStatusResponse evaluateAssignmentClosure(Long assignmentId, AuthenticatedUser user) {
        TeachingAssignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", assignmentId));
        accessPolicy.assertCanAccessTeachingAssignment(assignment, user);
        return buildStatusResponse(assignment);
    }

    @Transactional(readOnly = true)
    public List<DiaryClosureStatusResponse.ActionableReminder> listMyActionableReminders(AuthenticatedUser user) {
        List<TeachingAssignment> assignments;
        if (user.isManager()) {
            assignments = assignmentRepository.findFiltered(null, null, null, null, TeachingAssignmentStatus.ACTIVE);
        } else {
            Long teacherId = accessPolicy.resolveCurrentTeacherIdOrNull(user);
            assignments = assignmentRepository.findFiltered(teacherId, null, null, null, TeachingAssignmentStatus.ACTIVE);
        }
        List<DiaryClosureStatusResponse.ActionableReminder> all = new ArrayList<>();
        for (TeachingAssignment ta : assignments) {
            DiaryClosureStatusResponse evaluated = buildStatusResponse(ta);
            if (evaluated.status() != DiaryClosureStatus.CLOSED) {
                all.addAll(evaluated.reminders());
            }
        }
        return all;
    }

    @Transactional
    public DiaryClosureStatusResponse submitForClosure(Long assignmentId, String notes, AuthenticatedUser user) {
        TeachingAssignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", assignmentId));
        accessPolicy.assertCanAccessTeachingAssignment(assignment, user);

        DiaryClosureStatusResponse current = buildStatusResponse(assignment);
        if (current.status() == DiaryClosureStatus.CLOSED) {
            throw new BusinessRuleException("Class diary is already CLOSED");
        }
        if (current.status() == DiaryClosureStatus.SUBMITTED) {
            throw new BusinessRuleException("Class diary has already been SUBMITTED for closure");
        }
        if (!current.readyToSubmit()) {
            String firstBlocker = current.reminders().stream()
                    .filter(r -> "BLOCKER".equals(r.severity()))
                    .map(DiaryClosureStatusResponse.ActionableReminder::title)
                    .findFirst()
                    .orElse("Unresolved pending work");
            throw new BusinessRuleException(
                    "Cannot submit diary with " + current.blockerCount() + " unresolved blocker(s): " + firstBlocker
            );
        }

        Instant now = Instant.now();
        ClassDiaryClosure entity = closureRepository.findByTeachingAssignmentId(assignmentId)
                .orElseGet(() -> {
                    ClassDiaryClosure c = new ClassDiaryClosure();
                    c.setTeachingAssignment(assignment);
                    return c;
                });
        entity.setStatus(DiaryClosureStatus.SUBMITTED);
        entity.setSubmittedAt(now);
        entity.setSubmittedByEmail(user != null ? user.email() : null);
        entity.setClosureNotes(trimOrNull(notes));
        entity.setUpdatedAt(now);
        closureRepository.saveAndFlush(entity);

        return buildStatusResponse(assignment);
    }

    @Transactional
    public DiaryClosureStatusResponse closeDiary(Long assignmentId, String notes, AuthenticatedUser user) {
        if (user == null || !user.isManager()) {
            throw new AccessDeniedException("Only school managers can finalize and close a class diary");
        }
        TeachingAssignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", assignmentId));

        DiaryClosureStatusResponse current = buildStatusResponse(assignment);
        if (current.status() == DiaryClosureStatus.CLOSED) {
            throw new BusinessRuleException("Class diary is already CLOSED");
        }
        if (!current.readyToSubmit()) {
            throw new BusinessRuleException(
                    "Cannot close diary while " + current.blockerCount() + " blocker(s) remain unresolved"
            );
        }

        Instant now = Instant.now();
        ClassDiaryClosure entity = closureRepository.findByTeachingAssignmentId(assignmentId)
                .orElseGet(() -> {
                    ClassDiaryClosure c = new ClassDiaryClosure();
                    c.setTeachingAssignment(assignment);
                    return c;
                });
        if (entity.getSubmittedAt() == null) {
            entity.setSubmittedAt(now);
            entity.setSubmittedByEmail(user.email());
        }
        entity.setStatus(DiaryClosureStatus.CLOSED);
        entity.setClosedAt(now);
        entity.setClosedByEmail(user.email());
        if (notes != null && !notes.isBlank()) {
            entity.setClosureNotes(notes.trim());
        }
        entity.setUpdatedAt(now);
        closureRepository.saveAndFlush(entity);

        return buildStatusResponse(assignment);
    }

    @Transactional
    public DiaryClosureStatusResponse reopenDiary(Long assignmentId, String reason, AuthenticatedUser user) {
        if (user == null || !user.isManager()) {
            throw new AccessDeniedException("Only school managers can reopen a submitted or closed class diary");
        }
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("A reason is required to reopen a class diary");
        }
        TeachingAssignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", assignmentId));
        ClassDiaryClosure entity = closureRepository.findByTeachingAssignmentId(assignmentId)
                .orElseThrow(() -> new BusinessRuleException("Class diary is already OPEN"));
        if (entity.getStatus() == DiaryClosureStatus.OPEN) {
            throw new BusinessRuleException("Class diary is already OPEN");
        }

        Instant now = Instant.now();
        entity.setStatus(DiaryClosureStatus.OPEN);
        entity.setReopenedAt(now);
        entity.setReopenedByEmail(user.email());
        entity.setReopenReason(reason.trim());
        entity.setUpdatedAt(now);
        closureRepository.saveAndFlush(entity);

        return buildStatusResponse(assignment);
    }

    private DiaryClosureStatusResponse buildStatusResponse(TeachingAssignment assignment) {
        String label = formatAssignmentLabel(assignment);
        ClassDiaryClosure closure = closureRepository.findByTeachingAssignmentId(assignment.getId()).orElse(null);
        DiaryClosureStatus status = closure != null ? closure.getStatus() : DiaryClosureStatus.OPEN;

        List<Enrollment> enrolled = enrollmentRepository.findFiltered(
                null,
                assignment.getClassroom().getId(),
                assignment.getAcademicPeriod().getId(),
                EnrollmentStatus.ACTIVE
        );
        List<AttendanceSession> sessions = attendanceSessionRepository.findByAssignmentWithRecords(assignment.getId());
        List<LessonJournalEntry> journals = journalRepository.findByAssignmentOrdered(assignment.getId());

        int attendancePeriods = sessions.stream().mapToInt(AttendanceSession::getTeachingPeriods).sum();
        List<LessonJournalEntry> recordedJournals = journals.stream()
                .filter(j -> j.getStatus() == LessonJournalStatus.RECORDED)
                .toList();
        List<LessonJournalEntry> draftJournals = journals.stream()
                .filter(j -> j.getStatus() == LessonJournalStatus.DRAFT)
                .toList();

        int belowThresholdCount = countStudentsBelowThreshold(enrolled, sessions);

        List<DiaryClosureStatusResponse.ActionableReminder> reminders = new ArrayList<>();
        if (!enrolled.isEmpty() && sessions.isEmpty()) {
            reminders.add(new DiaryClosureStatusResponse.ActionableReminder(
                    assignment.getId(),
                    label,
                    "MISSING_ATTENDANCE",
                    "BLOCKER",
                    "No attendance sessions recorded",
                    "Record at least one daily attendance session before submitting this class diary.",
                    "attendance",
                    "Open Attendance"
            ));
        }
        if (!draftJournals.isEmpty()) {
            reminders.add(new DiaryClosureStatusResponse.ActionableReminder(
                    assignment.getId(),
                    label,
                    "UNCONFIRMED_DRAFT_JOURNALS",
                    "BLOCKER",
                    draftJournals.size() + " lesson journal entry(ies) still in DRAFT",
                    "Review each draft lesson and mark it RECORDED (or cancel it if not taught) before closure.",
                    "journal",
                    "Review Lesson Journal"
            ));
        }
        if (recordedJournals.isEmpty()) {
            reminders.add(new DiaryClosureStatusResponse.ActionableReminder(
                    assignment.getId(),
                    label,
                    "NO_RECORDED_LESSONS",
                    "BLOCKER",
                    "No taught lessons recorded",
                    "Record at least one taught lesson in the Lesson Journal before submitting this class diary.",
                    "journal",
                    "Record Lesson"
            ));
        }

        Set<LocalDate> recordedJournalDates = recordedJournals.stream()
                .map(LessonJournalEntry::getLessonDate)
                .collect(Collectors.toSet());
        List<LocalDate> attendanceDatesWithoutJournal = sessions.stream()
                .map(AttendanceSession::getAttendanceDate)
                .filter(d -> !recordedJournalDates.contains(d))
                .toList();
        if (!attendanceDatesWithoutJournal.isEmpty()) {
            reminders.add(new DiaryClosureStatusResponse.ActionableReminder(
                    assignment.getId(),
                    label,
                    "ATTENDANCE_WITHOUT_JOURNAL",
                    "WARNING",
                    attendanceDatesWithoutJournal.size() + " attendance day(s) have no matching lesson journal",
                    "Dates missing journal content: " + attendanceDatesWithoutJournal.stream()
                            .limit(5).map(LocalDate::toString).collect(Collectors.joining(", ")),
                    "journal",
                    "Complete Lesson Journal"
            ));
        }
        if (belowThresholdCount > 0) {
            reminders.add(new DiaryClosureStatusResponse.ActionableReminder(
                    assignment.getId(),
                    label,
                    "LOW_ATTENDANCE_ALERT",
                    "WARNING",
                    belowThresholdCount + " student(s) below " + minimumAttendancePercentage + "% attendance",
                    "Verify excused absences or pedagogical follow-up before final term closure.",
                    "attendance",
                    "Review Term Grid"
            ));
        }

        int blockers = (int) reminders.stream().filter(r -> "BLOCKER".equals(r.severity())).count();
        int warnings = (int) reminders.stream().filter(r -> "WARNING".equals(r.severity())).count();

        return new DiaryClosureStatusResponse(
                assignment.getId(),
                label,
                status,
                blockers == 0,
                enrolled.size(),
                sessions.size(),
                attendancePeriods,
                recordedJournals.size(),
                draftJournals.size(),
                belowThresholdCount,
                blockers,
                warnings,
                closure != null ? closure.getSubmittedAt() : null,
                closure != null ? closure.getSubmittedByEmail() : null,
                closure != null ? closure.getClosedAt() : null,
                closure != null ? closure.getClosedByEmail() : null,
                closure != null ? closure.getClosureNotes() : null,
                closure != null ? closure.getReopenedAt() : null,
                closure != null ? closure.getReopenedByEmail() : null,
                closure != null ? closure.getReopenReason() : null,
                reminders
        );
    }

    private int countStudentsBelowThreshold(List<Enrollment> enrolled, List<AttendanceSession> sessions) {
        if (enrolled.isEmpty() || sessions.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (Enrollment e : enrolled) {
            int recorded = 0;
            int absent = 0;
            for (AttendanceSession session : sessions) {
                AttendanceRecord matched = session.getRecords().stream()
                        .filter(r -> r.getStudentId().equals(e.getStudentId()))
                        .findFirst()
                        .orElse(null);
                if (matched != null) {
                    recorded += session.getTeachingPeriods();
                    if (matched.getStatus() == AttendanceStatus.ABSENT) {
                        absent += session.getTeachingPeriods();
                    }
                }
            }
            if (recorded > 0) {
                BigDecimal pct = BigDecimal.valueOf(Math.max(0, recorded - absent))
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(recorded), 2, RoundingMode.HALF_UP);
                if (pct.compareTo(minimumAttendancePercentage) < 0) {
                    count++;
                }
            }
        }
        return count;
    }

    private String formatAssignmentLabel(TeachingAssignment ta) {
        Classroom c = ta.getClassroom();
        String schoolPrefix = c.getSchoolCode() != null && !c.getSchoolCode().isBlank() ? c.getSchoolCode() + " · " : "";
        return schoolPrefix + c.getGrade() + " " + c.getName() + " (" + c.getShift() + ", " + c.getSchoolYear()
                + ") — " + ta.getSubject().getName() + " (" + ta.getAcademicPeriod().getCode() + ")";
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
