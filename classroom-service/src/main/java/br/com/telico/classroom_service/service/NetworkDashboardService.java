package br.com.telico.classroom_service.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.model.AttendanceRecord;
import br.com.telico.classroom_service.model.AttendanceSession;
import br.com.telico.classroom_service.model.AttendanceStatus;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;

/**
 * Read-only, role-scoped education network management dashboard consolidating multi-school
 * indicators, rankings, deterministic < 75.00% LDB Art. 24 dropout alerts, and LGPD-safe
 * aggregate accountability exports (Epic #138 / Issue #148).
 */
@Service
public class NetworkDashboardService {

    public static final BigDecimal STATUTORY_MINIMUM_ATTENDANCE_PCT = new BigDecimal("75.00");
    public static final String ACCOUNTABILITY_PRIVACY_NOTICE =
            "LGPD aggregate accountability export: school-level metrics only; excludes individual student IDs, names, and CPFs.";

    public record SchoolIndicatorRow(
            int rank,
            String schoolCode,
            int classroomsCount,
            int activeEnrollments,
            int cancelledOrDroppedEnrollments,
            BigDecimal dropoutRatePct,
            BigDecimal averageAttendancePct,
            int studentsBelow75Count
    ) {}

    public record NetworkOverviewResponse(
            Instant generatedAt,
            boolean readOnly,
            String sortBy,
            int totalSchools,
            int totalActiveEnrollments,
            BigDecimal networkAverageAttendancePct,
            int totalBelow75Alerts,
            String privacyNotice,
            List<SchoolIndicatorRow> schools
    ) {}

    public record DropoutRiskAlert(
            String schoolCode,
            Long classroomId,
            String classroomLabel,
            Long studentId,
            int attendedPeriods,
            int totalRecordedPeriods,
            BigDecimal attendancePercentage,
            LocalDate firstDate,
            LocalDate lastDate,
            String explanation
    ) {}

    private final ClassroomRepository classroomRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final TeachingAssignmentRepository assignmentRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;

    public NetworkDashboardService(
            ClassroomRepository classroomRepository,
            EnrollmentRepository enrollmentRepository,
            TeachingAssignmentRepository assignmentRepository,
            AttendanceSessionRepository attendanceSessionRepository
    ) {
        this.classroomRepository = classroomRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.assignmentRepository = assignmentRepository;
        this.attendanceSessionRepository = attendanceSessionRepository;
    }

    /**
     * Exact LDB Art. 24 VI boundary check: 74.99% triggers alert; 75.00% does NOT trigger.
     */
    public static boolean isBelowStatutoryAttendanceThreshold(BigDecimal attendancePct) {
        return attendancePct != null && attendancePct.compareTo(STATUTORY_MINIMUM_ATTENDANCE_PCT) < 0;
    }

    @Transactional(readOnly = true)
    public NetworkOverviewResponse buildNetworkOverview(
            Long academicPeriodId,
            String sortBy,
            AuthenticatedUser user
    ) {
        requireManager(user);
        List<Classroom> allClassrooms = classroomRepository.findAll();
        Map<String, List<Classroom>> bySchool = new LinkedHashMap<>();
        for (Classroom c : allClassrooms) {
            String code = normalizeSchool(c.getSchoolCode());
            bySchool.computeIfAbsent(code, k -> new ArrayList<>()).add(c);
        }

        List<Enrollment> allEnrollments = enrollmentRepository.findFiltered(null, null, academicPeriodId, null);
        List<DropoutRiskAlert> allAlerts = computeDropoutAlerts(academicPeriodId, null);

        Map<String, List<DropoutRiskAlert>> alertsBySchool = new LinkedHashMap<>();
        for (DropoutRiskAlert a : allAlerts) {
            alertsBySchool.computeIfAbsent(a.schoolCode(), k -> new ArrayList<>()).add(a);
        }

        Map<String, int[]> schoolPeriodTotals = computeSchoolAttendanceTotals(academicPeriodId);

        List<SchoolIndicatorRow> rawRows = new ArrayList<>();
        int totalActive = 0;
        long networkAttended = 0;
        long networkRecorded = 0;

        for (Map.Entry<String, List<Classroom>> entry : bySchool.entrySet()) {
            String schoolCode = entry.getKey();
            List<Classroom> schoolClasses = entry.getValue();
            List<Long> classIds = schoolClasses.stream().map(Classroom::getId).toList();

            int active = 0;
            int cancelled = 0;
            for (Enrollment e : allEnrollments) {
                if (classIds.contains(e.getClassroom().getId())) {
                    if (e.getStatus() == EnrollmentStatus.ACTIVE) {
                        active++;
                    } else if (e.getStatus() == EnrollmentStatus.CANCELLED) {
                        cancelled++;
                    }
                }
            }
            totalActive += active;
            int denomEnroll = active + cancelled;
            BigDecimal dropoutPct = denomEnroll == 0 ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.valueOf(cancelled * 100.0 / denomEnroll).setScale(2, RoundingMode.HALF_UP);

            int[] attTotals = schoolPeriodTotals.getOrDefault(schoolCode, new int[]{0, 0});
            networkAttended += attTotals[0];
            networkRecorded += attTotals[1];
            BigDecimal avgAtt = attTotals[1] == 0 ? null
                    : BigDecimal.valueOf(attTotals[0] * 100.0 / attTotals[1]).setScale(2, RoundingMode.HALF_UP);

            int below75 = alertsBySchool.getOrDefault(schoolCode, List.of()).size();
            rawRows.add(new SchoolIndicatorRow(
                    0, schoolCode, schoolClasses.size(), active, cancelled, dropoutPct, avgAtt, below75
            ));
        }

        String effectiveSort = (sortBy == null || sortBy.isBlank()) ? "attendanceRate" : sortBy.trim();
        Comparator<SchoolIndicatorRow> comparator = switch (effectiveSort) {
            case "activeEnrollments" -> Comparator.comparingInt(SchoolIndicatorRow::activeEnrollments).reversed();
            case "dropoutRiskCount" -> Comparator.comparingInt(SchoolIndicatorRow::studentsBelow75Count).reversed();
            default -> Comparator.comparing(
                    (SchoolIndicatorRow r) -> r.averageAttendancePct() != null ? r.averageAttendancePct() : new BigDecimal("-1"),
                    Comparator.reverseOrder()
            );
        };
        rawRows.sort(comparator.thenComparing(SchoolIndicatorRow::schoolCode));

        List<SchoolIndicatorRow> ranked = new ArrayList<>();
        for (int i = 0; i < rawRows.size(); i++) {
            SchoolIndicatorRow r = rawRows.get(i);
            ranked.add(new SchoolIndicatorRow(
                    i + 1, r.schoolCode(), r.classroomsCount(), r.activeEnrollments(),
                    r.cancelledOrDroppedEnrollments(), r.dropoutRatePct(), r.averageAttendancePct(), r.studentsBelow75Count()
            ));
        }

        BigDecimal networkAvg = networkRecorded == 0 ? null
                : BigDecimal.valueOf(networkAttended * 100.0 / networkRecorded).setScale(2, RoundingMode.HALF_UP);

        return new NetworkOverviewResponse(
                Instant.now(), true, effectiveSort, ranked.size(), totalActive,
                networkAvg, allAlerts.size(), ACCOUNTABILITY_PRIVACY_NOTICE, ranked
        );
    }

    @Transactional(readOnly = true)
    public List<DropoutRiskAlert> listDropoutRiskAlerts(
            Long academicPeriodId,
            String schoolCode,
            AuthenticatedUser user
    ) {
        requireManager(user);
        String normSchool = (schoolCode == null || schoolCode.isBlank()) ? null : schoolCode.trim().toUpperCase();
        return computeDropoutAlerts(academicPeriodId, normSchool);
    }

    @Transactional(readOnly = true)
    public String exportAccountabilityCsv(Long academicPeriodId, String sortBy, AuthenticatedUser user) {
        NetworkOverviewResponse overview = buildNetworkOverview(academicPeriodId, sortBy, user);
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("# EduTrack Education Network Accountability Report - ").append(ACCOUNTABILITY_PRIVACY_NOTICE).append("\n");
        sb.append("rank,school_code,classrooms,active_enrollments,cancelled_enrollments,dropout_rate_pct,average_attendance_pct,students_below_75_count\n");
        for (SchoolIndicatorRow row : overview.schools()) {
            sb.append(csvCell(row.rank())).append(',')
                    .append(csvCell(row.schoolCode())).append(',')
                    .append(csvCell(row.classroomsCount())).append(',')
                    .append(csvCell(row.activeEnrollments())).append(',')
                    .append(csvCell(row.cancelledOrDroppedEnrollments())).append(',')
                    .append(csvCell(row.dropoutRatePct())).append(',')
                    .append(csvCell(row.averageAttendancePct() != null ? row.averageAttendancePct() : "N/A")).append(',')
                    .append(csvCell(row.studentsBelow75Count()))
                    .append('\n');
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String exportAccountabilityHtml(Long academicPeriodId, String sortBy, AuthenticatedUser user) {
        NetworkOverviewResponse overview = buildNetworkOverview(academicPeriodId, sortBy, user);
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"UTF-8\">")
                .append("<title>EduTrack Network Accountability Report</title></head><body><main>")
                .append("<h1>Painel da Rede de Ensino — Prestação de Contas</h1>")
                .append("<p>Escolas: ").append(overview.totalSchools())
                .append(" | Matrículas ativas: ").append(overview.totalActiveEnrollments())
                .append(" | Alertas &lt; 75%: ").append(overview.totalBelow75Alerts()).append("</p>")
                .append("<p><small>").append(escapeHtml(ACCOUNTABILITY_PRIVACY_NOTICE)).append("</small></p>")
                .append("<table><caption>Indicadores consolidados por escola</caption><thead><tr>")
                .append("<th scope=\"col\">Posição</th><th scope=\"col\">Escola</th><th scope=\"col\">Turmas</th>")
                .append("<th scope=\"col\">Matrículas Ativas</th><th scope=\"col\">Frequência Média (%)</th><th scope=\"col\">Alertas &lt; 75%</th>")
                .append("</tr></thead><tbody>");
        for (SchoolIndicatorRow r : overview.schools()) {
            html.append("<tr><td>").append(r.rank()).append("</td><td>")
                    .append(escapeHtml(r.schoolCode())).append("</td><td>")
                    .append(r.classroomsCount()).append("</td><td>")
                    .append(r.activeEnrollments()).append("</td><td>")
                    .append(r.averageAttendancePct() != null ? r.averageAttendancePct() + "%" : "—").append("</td><td>")
                    .append(r.studentsBelow75Count()).append("</td></tr>");
        }
        html.append("</tbody></table></main></body></html>");
        return html.toString();
    }

    private Map<String, int[]> computeSchoolAttendanceTotals(Long academicPeriodId) {
        List<TeachingAssignment> assignments = assignmentRepository.findFiltered(
                null, null, null, academicPeriodId, TeachingAssignmentStatus.ACTIVE);
        Map<String, int[]> totals = new LinkedHashMap<>();
        for (TeachingAssignment ta : assignments) {
            String school = normalizeSchool(ta.getClassroom().getSchoolCode());
            List<AttendanceSession> sessions = attendanceSessionRepository.findByAssignmentWithRecords(ta.getId());
            int[] acc = totals.computeIfAbsent(school, k -> new int[]{0, 0});
            for (AttendanceSession s : sessions) {
                int periods = s.getTeachingPeriods() != null ? s.getTeachingPeriods() : 1;
                if (s.getRecords() != null) {
                    for (AttendanceRecord r : s.getRecords()) {
                        acc[1] += periods;
                        if (r.getStatus() != AttendanceStatus.ABSENT) {
                            acc[0] += periods;
                        }
                    }
                }
            }
        }
        return totals;
    }

    private List<DropoutRiskAlert> computeDropoutAlerts(Long academicPeriodId, String schoolFilter) {
        List<TeachingAssignment> assignments = assignmentRepository.findFiltered(
                null, null, null, academicPeriodId, TeachingAssignmentStatus.ACTIVE);

        // Key: schoolCode|classroomId|studentId
        record StudentKey(String schoolCode, Long classroomId, String classroomLabel, Long studentId) {}
        class Acc {
            int attended;
            int total;
            LocalDate firstDate;
            LocalDate lastDate;
        }

        Map<StudentKey, Acc> map = new LinkedHashMap<>();
        for (TeachingAssignment ta : assignments) {
            String school = normalizeSchool(ta.getClassroom().getSchoolCode());
            if (schoolFilter != null && !schoolFilter.equalsIgnoreCase(school)) {
                continue;
            }
            String clsLabel = ta.getClassroom().getGrade() + " " + ta.getClassroom().getName();
            List<AttendanceSession> sessions = attendanceSessionRepository.findByAssignmentWithRecords(ta.getId());
            for (AttendanceSession s : sessions) {
                int periods = s.getTeachingPeriods() != null ? s.getTeachingPeriods() : 1;
                if (s.getRecords() != null) {
                    for (AttendanceRecord r : s.getRecords()) {
                        StudentKey key = new StudentKey(school, ta.getClassroom().getId(), clsLabel, r.getStudentId());
                        Acc acc = map.computeIfAbsent(key, k -> new Acc());
                        acc.total += periods;
                        if (r.getStatus() != AttendanceStatus.ABSENT) {
                            acc.attended += periods;
                        }
                        if (s.getAttendanceDate() != null) {
                            if (acc.firstDate == null || s.getAttendanceDate().isBefore(acc.firstDate)) {
                                acc.firstDate = s.getAttendanceDate();
                            }
                            if (acc.lastDate == null || s.getAttendanceDate().isAfter(acc.lastDate)) {
                                acc.lastDate = s.getAttendanceDate();
                            }
                        }
                    }
                }
            }
        }

        List<DropoutRiskAlert> alerts = new ArrayList<>();
        for (Map.Entry<StudentKey, Acc> e : map.entrySet()) {
            Acc acc = e.getValue();
            if (acc.total == 0) continue;
            BigDecimal pct = BigDecimal.valueOf(acc.attended * 100.0 / acc.total).setScale(2, RoundingMode.HALF_UP);
            if (isBelowStatutoryAttendanceThreshold(pct)) {
                StudentKey k = e.getKey();
                alerts.add(new DropoutRiskAlert(
                        k.schoolCode(), k.classroomId(), k.classroomLabel(), k.studentId(),
                        acc.attended, acc.total, pct, acc.firstDate, acc.lastDate,
                        "Student attended " + acc.attended + " of " + acc.total + " recorded periods ("
                                + pct + "% < 75.00% LDB Art. 24 minimum) between " + acc.firstDate + " and " + acc.lastDate
                ));
            }
        }
        return alerts;
    }

    private void requireManager(AuthenticatedUser user) {
        if (user == null || !user.isManager()) {
            throw new AccessDeniedException("Only MANAGER users can access network management indicators");
        }
    }

    private String normalizeSchool(String code) {
        return (code == null || code.isBlank()) ? "UNASSIGNED" : code.trim().toUpperCase();
    }

    private String csvCell(Object raw) {
        if (raw == null) return "";
        String text = String.valueOf(raw).replace("\r", " ").replace("\n", " ");
        if (!text.isEmpty() && "=+-@\t".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        if (text.contains(",") || text.contains("\"") || text.contains("'")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private String escapeHtml(String raw) {
        if (raw == null) return "";
        return raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
