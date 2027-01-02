package br.com.telico.classroom_service.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.model.AttendanceRecord;
import br.com.telico.classroom_service.model.AttendanceSession;
import br.com.telico.classroom_service.model.AttendanceStatus;
import br.com.telico.classroom_service.model.TransportBoardingEvent;
import br.com.telico.classroom_service.model.TransportRoster;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.TransportBoardingEventRepository;
import br.com.telico.classroom_service.repository.TransportRosterRepository;

/**
 * LGPD-minimized school transport roster synchronization, idempotent boarding ingestion,
 * boarding-vs-attendance discrepancy alerts, and transport-failure absence dashboard (#146, ADR 0012).
 */
@Service
public class SchoolTransportService {

    private static final Set<String> VALID_STATUSES = Set.of("BOARDED", "ROUTE_FAILURE", "NO_SHOW");

    public record DiscrepancyAlert(
            Long studentId,
            String routeCode,
            String discrepancyType,
            String severity,
            String detail
    ) {}

    public record ReconciliationResponse(
            Long assignmentId,
            LocalDate date,
            int transportEnrolledStudentsChecked,
            int nonTransportStudentsSkipped,
            int boardedWithoutAttendanceCount,
            int attendedWithoutBoardingCount,
            int transportFailureAbsenceCount,
            List<DiscrepancyAlert> alerts
    ) {}

    public record RouteFailureSummary(String schoolCode, String routeCode, long affectedStudents) {}

    public record TransportFailureDashboardResponse(
            LocalDate date,
            String schoolCodeFilter,
            long totalTransportFailureEvents,
            List<RouteFailureSummary> routes
    ) {}

    private final TransportRosterRepository rosterRepository;
    private final TransportBoardingEventRepository boardingRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;

    public SchoolTransportService(
            TransportRosterRepository rosterRepository,
            TransportBoardingEventRepository boardingRepository,
            AttendanceSessionRepository attendanceSessionRepository
    ) {
        this.rosterRepository = rosterRepository;
        this.boardingRepository = boardingRepository;
        this.attendanceSessionRepository = attendanceSessionRepository;
    }

    @Transactional
    public TransportRoster syncRoster(Long studentId, String schoolCode, String routeCode, boolean active) {
        if (studentId == null || schoolCode == null || schoolCode.isBlank() || routeCode == null || routeCode.isBlank()) {
            throw new BusinessRuleException("studentId, schoolCode, and routeCode are required");
        }
        String normSchool = schoolCode.trim().toUpperCase();
        String normRoute = routeCode.trim().toUpperCase();
        TransportRoster entry = rosterRepository.findByStudentIdAndRouteCode(studentId, normRoute)
                .orElseGet(TransportRoster::new);
        entry.setStudentId(studentId);
        entry.setSchoolCode(normSchool);
        entry.setRouteCode(normRoute);
        entry.setActive(active);
        entry.setSyncedAt(Instant.now());
        return rosterRepository.saveAndFlush(entry);
    }

    @Transactional
    public TransportBoardingEvent recordBoardingEvent(
            String idempotencyKey,
            Long studentId,
            String schoolCode,
            String routeCode,
            LocalDate serviceDate,
            String eventStatus
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || studentId == null
                || schoolCode == null || schoolCode.isBlank()
                || routeCode == null || routeCode.isBlank()
                || serviceDate == null || eventStatus == null || eventStatus.isBlank()) {
            throw new BusinessRuleException("idempotencyKey, studentId, schoolCode, routeCode, serviceDate, and eventStatus are required");
        }
        String normStatus = eventStatus.trim().toUpperCase();
        if (!VALID_STATUSES.contains(normStatus)) {
            throw new BusinessRuleException("eventStatus must be one of " + VALID_STATUSES);
        }
        return boardingRepository.findByIdempotencyKey(idempotencyKey.trim())
                .orElseGet(() -> {
                    TransportBoardingEvent evt = new TransportBoardingEvent();
                    evt.setIdempotencyKey(idempotencyKey.trim());
                    evt.setStudentId(studentId);
                    evt.setSchoolCode(schoolCode.trim().toUpperCase());
                    evt.setRouteCode(routeCode.trim().toUpperCase());
                    evt.setServiceDate(serviceDate);
                    evt.setEventStatus(normStatus);
                    evt.setRecordedAt(Instant.now());
                    return boardingRepository.saveAndFlush(evt);
                });
    }

    @Transactional(readOnly = true)
    public ReconciliationResponse reconcileAssignmentDate(Long assignmentId, LocalDate date) {
        Map<Long, TransportRoster> activeRosterByStudent = rosterRepository.findByActiveTrue().stream()
                .collect(Collectors.toMap(TransportRoster::getStudentId, r -> r, (a, b) -> a));

        Map<Long, TransportBoardingEvent> eventsByStudent = boardingRepository.findByServiceDate(date).stream()
                .collect(Collectors.toMap(TransportBoardingEvent::getStudentId, e -> e, (a, b) -> b));

        AttendanceSession session = attendanceSessionRepository.findByAssignmentWithRecords(assignmentId).stream()
                .filter(s -> date.equals(s.getAttendanceDate()))
                .findFirst()
                .orElse(null);

        List<DiscrepancyAlert> alerts = new ArrayList<>();
        int checked = 0;
        int skipped = 0;
        int boardedWithoutAtt = 0;
        int attendedWithoutBoard = 0;
        int routeFailureAbsences = 0;

        if (session != null && session.getRecords() != null) {
            for (AttendanceRecord rec : session.getRecords()) {
                TransportRoster roster = activeRosterByStudent.get(rec.getStudentId());
                if (roster == null) {
                    skipped++;
                    continue;
                }
                checked++;
                TransportBoardingEvent evt = eventsByStudent.get(rec.getStudentId());
                String boardingStatus = evt != null ? evt.getEventStatus() : "NONE";

                if ("BOARDED".equals(boardingStatus) && rec.getStatus() == AttendanceStatus.ABSENT) {
                    boardedWithoutAtt++;
                    alerts.add(new DiscrepancyAlert(
                            rec.getStudentId(),
                            roster.getRouteCode(),
                            "BOARDED_WITHOUT_ATTENDANCE",
                            "HIGH",
                            "Safety alert: student boarded route " + roster.getRouteCode() + " but is marked ABSENT in class"
                    ));
                } else if (!"BOARDED".equals(boardingStatus)
                        && (rec.getStatus() == AttendanceStatus.PRESENT || rec.getStatus() == AttendanceStatus.LATE)) {
                    attendedWithoutBoard++;
                    alerts.add(new DiscrepancyAlert(
                            rec.getStudentId(),
                            roster.getRouteCode(),
                            "ATTENDED_WITHOUT_BOARDING",
                            "WARNING",
                            "Transport-enrolled student attended class without a recorded boarding on route " + roster.getRouteCode()
                    ));
                } else if ("ROUTE_FAILURE".equals(boardingStatus) && rec.getStatus() == AttendanceStatus.ABSENT) {
                    routeFailureAbsences++;
                    alerts.add(new DiscrepancyAlert(
                            rec.getStudentId(),
                            roster.getRouteCode(),
                            "TRANSPORT_FAILURE_ABSENCE",
                            "INFO",
                            "Absence linked to school bus route failure (" + roster.getRouteCode() + ") — separate from truancy"
                    ));
                }
            }
        }

        return new ReconciliationResponse(
                assignmentId, date, checked, skipped,
                boardedWithoutAtt, attendedWithoutBoard, routeFailureAbsences, alerts
        );
    }

    @Transactional(readOnly = true)
    public TransportFailureDashboardResponse failureDashboard(LocalDate date, String schoolCode) {
        String normSchool = (schoolCode == null || schoolCode.isBlank()) ? null : schoolCode.trim().toUpperCase();
        List<TransportBoardingEvent> failures = boardingRepository.findByServiceDateAndEventStatus(date, "ROUTE_FAILURE")
                .stream()
                .filter(e -> normSchool == null || normSchool.equalsIgnoreCase(e.getSchoolCode()))
                .toList();

        Map<String, Long> byRoute = new LinkedHashMap<>();
        for (TransportBoardingEvent f : failures) {
            String key = f.getSchoolCode() + "|" + f.getRouteCode();
            byRoute.merge(key, 1L, Long::sum);
        }
        List<RouteFailureSummary> routes = byRoute.entrySet().stream()
                .map(e -> {
                    String[] parts = e.getKey().split("\\|", 2);
                    return new RouteFailureSummary(parts[0], parts[1], e.getValue());
                })
                .toList();
        return new TransportFailureDashboardResponse(date, normSchool, failures.size(), routes);
    }
}
