# ADR 0004 — Multi-School Isolation & `schoolCode` Claim Strategy

- **Status:** Accepted (Sprint 25 — Issue [#68](https://github.com/telicoscience/EduTrack-Microservices/issues/68))
- **Date:** 2026-12-31
- **Deciders:** EduTrack Architecture & Security Track

---

## 1. Context

`Classroom` and `AcademicPeriod` already carry an optional `schoolCode` attribute, and teachers can hold `TeachingAssignment`s across multiple schools. However, `MANAGER` accounts previously had global visibility across all schools in the database. As EduTrack evolves toward municipal/multi-school networks (Epic `#138`, `#139`, `#142`, `#148`), school-level isolation boundaries must be explicit and enforceable.

---

## 2. Decision

Adopt **Scoped `schoolCode` JWT Claims** as the standard isolation primitive across microservices without introducing premature multi-database tenant sharding:

1. **Identity Claim (`identity-service`)**:
   - `UserAccount.schoolCode` (normalized uppercase, nullable) is emitted as the optional `schoolCode` claim in signed HS256 JWTs (`JwtTokenService`).
   - **School-scoped manager (`role = MANAGER`, `schoolCode != null`)**: Authorized **only** for classrooms, academic periods, supervision reports, diary closures, and enrollments belonging to their assigned `schoolCode`.
   - **Network-level manager (`role = MANAGER`, `schoolCode == null`)**: Reserved for network/secretariat administrators operating across multiple schools (e.g., network dashboard `#148` and inter-school transfers `#142`).
2. **Teacher, Student & Guardian Isolation (Unchanged & Complementary)**:
   - **Teachers (`TEACHER`)**: Strictly scoped by explicit `TeachingAssignment` ownership (`teacherId`), which inherently scopes them to assigned classrooms/schools.
   - **Students (`STUDENT`)**: Strictly scoped by `linkedEntityId == studentId`.
   - **Guardians (`GUARDIAN`)**: Strictly scoped by **active** `GuardianStudentRelationship` verified dynamically against `student-service` (immediate revocation enforced).
3. **Incremental Service Rollout**:
   - **Phase 1 (Sprint 25 `#68`, Completed)**: Persist `UserAccount.schoolCode`, emit and verify `schoolCode` in `identity-service` JWTs, and lock the complete endpoint RBAC matrix across all 6 domain services with regression tests.
   - **Phase 2 (Pre-Network Pilot, `#142` / `#148`)**: Add `schoolCode` enforcement checks in `ClassroomAccessPolicy`, `StudentAccessPolicy`, and `GradeAccessPolicy` whenever a `MANAGER` JWT carries a non-null `schoolCode` (returning `403 Forbidden` on cross-school access attempts) and backfill `schoolCode` via Flyway migrations (`#85`).

---

## 3. Security Invariants

- **Never trust client-supplied `schoolCode` query params for authorization**: When a JWT contains `schoolCode`, server-side policies must ignore or reject requests targeting a different `schoolCode` with `403 Forbidden`.
- **Fail closed**: Requests without valid authentication always return `401 Unauthorized`; authenticated requests outside role, assignment, ownership, active guardian link, or school scope always return `403 Forbidden`.
- **No cross-school PII leakage**: Aggregated network exports (`#148`) must strip individual minor PII (CPF, address, guardian contacts) and expose only school-level metrics.
