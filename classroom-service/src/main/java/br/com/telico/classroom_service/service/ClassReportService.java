package br.com.telico.classroom_service.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.CalendarEventResponse;
import br.com.telico.classroom_service.dto.ClassDiaryReportResponse;
import br.com.telico.classroom_service.dto.DiaryClosureStatusResponse;
import br.com.telico.classroom_service.dto.LessonJournalResponse;
import br.com.telico.classroom_service.dto.SupervisionOverviewResponse;
import br.com.telico.classroom_service.dto.TermAttendanceGridResponse;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AttendanceSession;
import br.com.telico.classroom_service.model.LessonJournalStatus;
import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.security.ClassroomAccessPolicy;

@Service
public class ClassReportService {

    public static final String PRIVACY_NOTICE =
            "LGPD minimized report: excludes student CPF, home addresses, phone numbers, and guardian personal data.";

    private final TeachingAssignmentRepository assignmentRepository;
    private final ClassroomAccessPolicy accessPolicy;
    private final AttendanceService attendanceService;
    private final LessonJournalService journalService;
    private final SchoolCalendarService calendarService;
    private final DiaryClosureService closureService;
    private final AttendanceSessionRepository attendanceSessionRepository;

    public ClassReportService(
            TeachingAssignmentRepository assignmentRepository,
            ClassroomAccessPolicy accessPolicy,
            AttendanceService attendanceService,
            LessonJournalService journalService,
            SchoolCalendarService calendarService,
            DiaryClosureService closureService
    ) {
        this(assignmentRepository, accessPolicy, attendanceService, journalService, calendarService, closureService, null);
    }

    @Autowired
    public ClassReportService(
            TeachingAssignmentRepository assignmentRepository,
            ClassroomAccessPolicy accessPolicy,
            AttendanceService attendanceService,
            LessonJournalService journalService,
            SchoolCalendarService calendarService,
            DiaryClosureService closureService,
            AttendanceSessionRepository attendanceSessionRepository
    ) {
        this.assignmentRepository = assignmentRepository;
        this.accessPolicy = accessPolicy;
        this.attendanceService = attendanceService;
        this.journalService = journalService;
        this.calendarService = calendarService;
        this.closureService = closureService;
        this.attendanceSessionRepository = attendanceSessionRepository;
    }

    @Transactional(readOnly = true)
    public SupervisionOverviewResponse buildSupervisionOverview(
            Long academicPeriodId,
            String schoolCode,
            AuthenticatedUser user
    ) {
        if (user == null || !user.isManager()) {
            throw new AccessDeniedException("Only MANAGER users can access the supervision overview");
        }
        String normalizedSchool = schoolCode == null || schoolCode.isBlank() ? null : schoolCode.trim().toUpperCase();
        List<TeachingAssignment> assignments = assignmentRepository.findFiltered(
                null, null, null, academicPeriodId, TeachingAssignmentStatus.ACTIVE
        ).stream()
                .filter(ta -> normalizedSchool == null
                        || (ta.getClassroom().getSchoolCode() != null
                        && normalizedSchool.equalsIgnoreCase(ta.getClassroom().getSchoolCode())))
                .sorted(Comparator.comparing(ta -> ta.getClassroom().getId()))
                .toList();

        List<SupervisionOverviewResponse.AssignmentSupervisionItem> items = new ArrayList<>();
        int attentionCount = 0;

        for (TeachingAssignment assignment : assignments) {
            TermAttendanceGridResponse grid = attendanceService.getTermGrid(assignment.getId(), user);
            List<LessonJournalResponse> journals = journalService.listByAssignment(assignment.getId(), false, user);
            List<CalendarEventResponse> calendarEvents = calendarService.listEvents(
                    assignment.getAcademicPeriod().getId(),
                    assignment.getClassroom().getId(),
                    null,
                    null,
                    null,
                    false
            );
            DiaryClosureStatusResponse closure = closureService.evaluateAssignmentClosure(assignment.getId(), user);

            Set<java.time.LocalDate> recordedDates = grid.dates().stream()
                    .map(TermAttendanceGridResponse.DateColumn::attendanceDate)
                    .collect(Collectors.toSet());

            int makeupPeriods = calendarEvents.stream()
                    .filter(e -> e.eventType() == SchoolCalendarEventType.MAKE_UP_SATURDAY
                            || e.eventType() == SchoolCalendarEventType.INSTRUCTIONAL_DAY)
                    .mapToInt(e -> e.teachingPeriods() != null ? e.teachingPeriods() : 0)
                    .sum();

            int unrecordedMakeupPeriods = calendarEvents.stream()
                    .filter(e -> e.eventType() == SchoolCalendarEventType.MAKE_UP_SATURDAY
                            || e.eventType() == SchoolCalendarEventType.INSTRUCTIONAL_DAY)
                    .filter(e -> !recordedDates.contains(e.eventDate()))
                    .mapToInt(e -> e.teachingPeriods() != null ? e.teachingPeriods() : 0)
                    .sum();

            int recordedPeriods = grid.totalRecordedPeriods();
            int plannedPeriods = recordedPeriods + unrecordedMakeupPeriods;
            int unrecordedPeriods = unrecordedMakeupPeriods;
            int recordedJournals = (int) journals.stream()
                    .filter(j -> j.status() == LessonJournalStatus.RECORDED)
                    .count();
            int belowCount = (int) grid.students().stream()
                    .filter(TermAttendanceGridResponse.StudentRow::belowThreshold)
                    .count();

            Instant lastAttendanceAt = null;
            String lastRecordedByEmail = null;
            if (attendanceSessionRepository != null) {
                List<AttendanceSession> sessions = attendanceSessionRepository.findByAssignmentWithRecords(assignment.getId());
                AttendanceSession latest = sessions.stream()
                        .filter(s -> s.getUpdatedAt() != null)
                        .max(Comparator.comparing(AttendanceSession::getUpdatedAt))
                        .orElse(null);
                if (latest != null) {
                    lastAttendanceAt = latest.getUpdatedAt();
                    lastRecordedByEmail = latest.getRecordedByEmail();
                }
            }

            List<String> reasons = new ArrayList<>();
            if (unrecordedPeriods > 0) {
                reasons.add(unrecordedPeriods + " aula(s) letiva(s) prevista(s) sem chamada registrada");
            }
            if (grid.totalRecordedSessions() > recordedJournals) {
                int missingJournals = grid.totalRecordedSessions() - recordedJournals;
                reasons.add(missingJournals + " aula(s) com chamada sem conteúdo registrado");
            }
            if (belowCount > 0) {
                reasons.add(belowCount + " estudante(s) abaixo da frequência mínima");
            }
            if (!reasons.isEmpty()) {
                attentionCount++;
            }

            items.add(new SupervisionOverviewResponse.AssignmentSupervisionItem(
                    assignment.getId(),
                    assignment.getClassroom().getId(),
                    grid.schoolCode(),
                    grid.classroomLabel(),
                    grid.subjectLabel(),
                    assignment.getTeacher().getName(),
                    assignment.getAcademicPeriod().getId(),
                    grid.academicPeriodCode(),
                    plannedPeriods,
                    recordedPeriods,
                    makeupPeriods,
                    unrecordedPeriods,
                    recordedJournals,
                    belowCount,
                    closure.status(),
                    lastAttendanceAt,
                    lastRecordedByEmail,
                    reasons
            ));
        }

        return new SupervisionOverviewResponse(
                Instant.now(),
                user.email(),
                true,
                items.size(),
                attentionCount,
                items
        );
    }

    @Transactional(readOnly = true)
    public ClassDiaryReportResponse buildDiaryReport(
            Long assignmentId,
            boolean includeDraftJournals,
            AuthenticatedUser user
    ) {
        TeachingAssignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", assignmentId));
        accessPolicy.assertCanAccessTeachingAssignment(assignment, user);

        TermAttendanceGridResponse grid = attendanceService.getTermGrid(assignmentId, user);
        List<LessonJournalResponse> allJournals = journalService.listByAssignment(assignmentId, false, user);
        List<LessonJournalResponse> includedJournals = allJournals.stream()
                .filter(j -> includeDraftJournals || j.status() == LessonJournalStatus.RECORDED)
                .toList();
        List<CalendarEventResponse> calendarEvents = calendarService.listEvents(
                assignment.getAcademicPeriod().getId(),
                assignment.getClassroom().getId(),
                null,
                null,
                null,
                false
        );
        DiaryClosureStatusResponse closure = closureService.evaluateAssignmentClosure(assignmentId, user);

        int belowCount = (int) grid.students().stream()
                .filter(TermAttendanceGridResponse.StudentRow::belowThreshold)
                .count();
        int recordedLessons = (int) allJournals.stream()
                .filter(j -> j.status() == LessonJournalStatus.RECORDED)
                .count();

        return new ClassDiaryReportResponse(
                Instant.now(),
                user != null ? user.email() : null,
                PRIVACY_NOTICE,
                assignment.getId(),
                grid.schoolCode(),
                grid.classroomLabel(),
                grid.subjectLabel(),
                assignment.getTeacher().getName(),
                grid.academicPeriodCode(),
                grid.periodStartDate(),
                grid.periodEndDate(),
                closure.status(),
                closure.submittedAt(),
                closure.closedAt(),
                grid.minimumAttendancePercentage(),
                grid.denominatorUnit(),
                grid.formulaDescription(),
                grid.totalRecordedSessions(),
                grid.totalRecordedPeriods(),
                recordedLessons,
                belowCount,
                grid.dates(),
                grid.students(),
                includedJournals,
                calendarEvents
        );
    }

    @Transactional(readOnly = true)
    public String exportDiaryCsv(Long assignmentId, boolean includeDraftJournals, AuthenticatedUser user) {
        ClassDiaryReportResponse report = buildDiaryReport(assignmentId, includeDraftJournals, user);
        StringBuilder sb = new StringBuilder();
        // UTF-8 BOM for spreadsheet compatibility
        sb.append('\uFEFF');
        sb.append("Section,Field1,Field2,Field3,Field4,Field5,Field6\n");
        sb.append(csvRow("METADATA", "School", safe(report.schoolCode()), "Classroom", report.classroomLabel(), "Subject", report.subjectLabel()));
        sb.append(csvRow("METADATA", "Period", report.academicPeriodCode(), "Teacher", report.teacherName(), "DiaryStatus", report.diaryStatus().name()));
        sb.append(csvRow("METADATA", "MinAttendancePct", report.minimumAttendancePercentage().toPlainString(), "Denominator", report.denominatorUnit(), "Privacy", report.privacyNotice()));

        sb.append("\nATTENDANCE,StudentId,RecordedPeriods,PresentPeriods,AbsentPeriods,ExcusedPeriods,AttendancePct,BelowThreshold\n");
        for (TermAttendanceGridResponse.StudentRow row : report.attendanceStudents()) {
            sb.append(csvRow(
                    "ATTENDANCE",
                    String.valueOf(row.studentId()),
                    String.valueOf(row.totalRecordedPeriods()),
                    String.valueOf(row.presentPeriods()),
                    String.valueOf(row.absentPeriods()),
                    String.valueOf(row.excusedPeriods()),
                    row.attendancePercentage() != null ? row.attendancePercentage().toPlainString() : "N/A",
                    String.valueOf(row.belowThreshold())
            ));
        }

        sb.append("\nLESSON_JOURNAL,Date,Periods,Status,Topic,BNCC,ContentSummary\n");
        for (LessonJournalResponse entry : report.lessonJournals()) {
            sb.append(csvRow(
                    "LESSON_JOURNAL",
                    entry.lessonDate().toString(),
                    String.valueOf(entry.teachingPeriods()),
                    entry.status().name(),
                    entry.topic(),
                    safe(entry.bnccCodes()),
                    entry.contentSummary()
            ));
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String exportDiaryAccessibleHtml(Long assignmentId, boolean includeDraftJournals, AuthenticatedUser user) {
        ClassDiaryReportResponse report = buildDiaryReport(assignmentId, includeDraftJournals, user);
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"UTF-8\">\n");
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n");
        html.append("<title>Class Diary Report — ").append(escapeHtml(report.classroomLabel()))
                .append(" — ").append(escapeHtml(report.subjectLabel())).append("</title>\n");
        html.append("<style>")
                .append("body{font-family:system-ui,-apple-system,sans-serif;color:#111827;max-width:960px;margin:24px auto;padding:0 16px;line-height:1.5;}")
                .append("table{width:100%;border-collapse:collapse;margin:16px 0;}th,td{border:1px solid #cbd5e1;padding:8px 10px;text-align:left;}")
                .append("th{background:#f1f5f9;} .warn{color:#991b1b;font-weight:700;} .meta{background:#f8fafc;border:1px solid #cbd5e1;padding:12px;border-radius:6px;}")
                .append("</style>\n</head>\n<body>\n<main>\n");
        html.append("<h1>Class Attendance &amp; Diary Report</h1>\n");
        html.append("<section class=\"meta\" aria-label=\"Report metadata\">\n");
        html.append("<p><strong>School:</strong> ").append(escapeHtml(safe(report.schoolCode())))
                .append(" | <strong>Class:</strong> ").append(escapeHtml(report.classroomLabel()))
                .append(" | <strong>Subject:</strong> ").append(escapeHtml(report.subjectLabel())).append("</p>\n");
        html.append("<p><strong>Period:</strong> ").append(escapeHtml(report.academicPeriodCode()))
                .append(" (").append(report.periodStartDate()).append(" to ").append(report.periodEndDate()).append(")")
                .append(" | <strong>Teacher:</strong> ").append(escapeHtml(report.teacherName()))
                .append(" | <strong>Diary Status:</strong> ").append(report.diaryStatus()).append("</p>\n");
        html.append("<p><strong>Attendance Rule:</strong> Minimum ").append(report.minimumAttendancePercentage())
                .append("% (").append(report.denominatorUnit()).append(") — ")
                .append(escapeHtml(report.formulaDescription())).append("</p>\n");
        html.append("<p><em>").append(escapeHtml(report.privacyNotice())).append("</em></p>\n");
        html.append("</section>\n");

        html.append("<h2>Attendance Summary</h2>\n");
        html.append("<table><caption>Student attendance summary by recorded teaching periods</caption><thead><tr>")
                .append("<th scope=\"col\">Student ID</th><th scope=\"col\">Recorded</th><th scope=\"col\">Present</th>")
                .append("<th scope=\"col\">Absent</th><th scope=\"col\">Excused</th><th scope=\"col\">Rate</th><th scope=\"col\">Status</th>")
                .append("</tr></thead><tbody>\n");
        for (TermAttendanceGridResponse.StudentRow row : report.attendanceStudents()) {
            html.append("<tr><td>#").append(row.studentId()).append("</td>")
                    .append("<td>").append(row.totalRecordedPeriods()).append("</td>")
                    .append("<td>").append(row.presentPeriods()).append("</td>")
                    .append("<td>").append(row.absentPeriods()).append("</td>")
                    .append("<td>").append(row.excusedPeriods()).append("</td>")
                    .append("<td>").append(row.attendancePercentage() != null ? row.attendancePercentage() + "%" : "—").append("</td>")
                    .append("<td class=\"").append(row.belowThreshold() ? "warn" : "").append("\">")
                    .append(row.belowThreshold() ? escapeHtml(row.thresholdReason()) : "Regular")
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");

        html.append("<h2>Lesson Journal</h2>\n");
        html.append("<table><caption>Chronological lesson journal entries</caption><thead><tr>")
                .append("<th scope=\"col\">Date</th><th scope=\"col\">Periods</th><th scope=\"col\">Status</th>")
                .append("<th scope=\"col\">Topic</th><th scope=\"col\">BNCC</th><th scope=\"col\">Summary</th>")
                .append("</tr></thead><tbody>\n");
        for (LessonJournalResponse entry : report.lessonJournals()) {
            html.append("<tr><td>").append(entry.lessonDate()).append("</td>")
                    .append("<td>").append(entry.teachingPeriods()).append("</td>")
                    .append("<td>").append(entry.status()).append("</td>")
                    .append("<td>").append(escapeHtml(entry.topic())).append("</td>")
                    .append("<td>").append(escapeHtml(safe(entry.bnccCodes()))).append("</td>")
                    .append("<td>").append(escapeHtml(entry.contentSummary())).append("</td></tr>\n");
        }
        html.append("</tbody></table>\n</main>\n</body>\n</html>\n");
        return html.toString();
    }

    private String csvRow(String... cells) {
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) row.append(',');
            row.append(escapeCsv(cells[i]));
        }
        row.append('\n');
        return row.toString();
    }

    private String escapeCsv(String raw) {
        String value = raw == null ? "" : raw;
        // Neutralize spreadsheet formula injection
        if (!value.isEmpty() && ("=+-@\t\r".indexOf(value.charAt(0)) >= 0)) {
            value = "'" + value;
        }
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private String escapeHtml(String raw) {
        if (raw == null) return "";
        return raw.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }
}
