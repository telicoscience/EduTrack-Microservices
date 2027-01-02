# ADR 0012 — School Transport & Daily Attendance Cross-Check Integration

- **Status:** Accepted
- **Date:** 2027-01-02
- **Related Issues:** [#138](https://github.com/telicoscience/EduTrack-Microservices/issues/138), [#146](https://github.com/telicoscience/EduTrack-Microservices/issues/146)

## Context

Municipal education networks operate rural and urban school bus routes where two operational risks occur daily: (1) a student boards a school bus (`BOARDED`) but is recorded `ABSENT` in class (child-safety discrepancy), or (2) a bus route breaks down (`ROUTE_FAILURE`) and causes classroom absences that must not be misclassified as student truancy.

## Decision

Expose a minimized, idempotent REST integration boundary inside `classroom-service` (`/attendance/transport/**`, restricted to `MANAGER`/`TEACHER`):

1. **LGPD Data Minimization**: Transport synchronization exchanges only `{ studentId, schoolCode, routeCode, serviceDate, eventStatus }` — **zero CPF, home address, GPS coordinates, or guardian phone numbers**.
2. **Idempotency**: Boarding events carry a unique `idempotencyKey` (`uk_transport_boarding_key`) so retries from external municipal transport systems never duplicate rows.
3. **Deterministic Discrepancy Rules & Zero Non-Transport False Positives**:
   - Only students actively enrolled in `transport_rosters` are evaluated.
   - `BOARDED` + classroom `ABSENT` → `BOARDED_WITHOUT_ATTENDANCE` (`HIGH` safety alert).
   - Classroom `PRESENT` + no `BOARDED` record → `ATTENDED_WITHOUT_BOARDING` (`INFO`/`WARNING`).
   - Classroom `ABSENT` + `ROUTE_FAILURE` → `TRANSPORT_FAILURE_ABSENCE` (separated from unjustified truancy in the dashboard).
4. **Offline Mobile Grace Window**: Reconciliations are evaluated read-only against the current `AttendanceSession` state; when Boletim+ offline attendance queues sync later, re-running reconciliation reflects the updated ground truth immediately with zero stale mutations.

## Rollback Strategy

Transport endpoints and tables (`V4__school_transport_sync.sql`) are strictly additive and isolated from core `AttendanceService` writes.
