# Sprint 9 — Identity, Authentication, Authorization and Audit Architecture

> [!NOTE]
> This document defines the security architecture implemented in **Sprint 9 (Identity and Access)** across `identity-service` (`:8085`), `student-service` (`:8081`), `classroom-service` (`:8082`), `activity-service` (`:8083`), `grade-service` (`:8084`), and the React frontend (`:5173`).

---

## 1. Architectural Decisions

### ADR-009: Dedicated `identity-service` with Stateless HS256 JWTs
- **Decision**: Introduce `identity-service` (port `8085`, database `identity_db` on port `5437`) as the sole owner of `UserAccount` credentials (`BCryptPasswordEncoder`), role assignments, and JWT issuance.
- **Why**: Preserves the Sprint 6 domain boundary where `Student`, `Teacher`, and `Guardian` remain academic/directory records in their own services and only store optional correlation keys (`identityUserId`), never passwords or tokens.
- **Stateless verification**: Domain services (`student-service`, `classroom-service`, `activity-service`, `grade-service`) verify signed HS256 JWTs locally via Spring Security (`OncePerRequestFilter`) using the shared secret (`APP_JWT_SECRET`), avoiding synchronous auth bottlenecks on every request while forwarding the caller's `Authorization: Bearer <token>` header on inter-service REST calls.
- **Production hardening note**: The default `app.jwt.secret` in `application.properties` is strictly for local development/testing. Production deployments must inject a high-entropy secret via `APP_JWT_SECRET` (or migrate to asymmetric RS256/JWKS) and terminate TLS/HTTPS at the ingress/gateway (Sprint 12).

### ADR-010: Server-Side Identity Binding & Resource-Level Authorization
- **Decision**: Never trust client-supplied `studentId`, `teacherId`, or `guardianId` to authorize access. Every restricted resource resolves the caller's identity from the verified JWT (`sub` = `identityUserId`, plus optional `linkedEntityId` fallback) and validates ownership/relationships on the server.
- **Cross-service authorization checks**:
  - `activity-service` and `grade-service` verify active `TeachingAssignment` ownership in `classroom-service` whenever a `TEACHER` mutates activities or records/updates grades.
  - Report cards and averages use the same active-assignment grade filter as individual grade queries, before calculating aggregates or exposing nested grades.
  - For a new teacher-recorded grade, `grade-service` also verifies student enrollment in the activity's classroom and academic period through `GET /enrollments`. `ACTIVE`, `TRANSFERRED` and `COMPLETED` establish academic membership; `CANCELLED` or absent records do not. This permits historically valid grades after transfers while keeping the teacher's assignment restriction. The check fails closed with `403` for invalid membership and `503` when the registry is unavailable. Existing grade corrections retain their assignment and audit rules; manager behavior is unchanged.
  - `grade-service` and `classroom-service` verify active student/guardian access against `student-service` (`/students/me` for `STUDENT`, `/guardians/me/students?activeOnly=true` for `GUARDIAN`).
  - Revoking a `GuardianStudentRelationship` or deactivating a `Guardian` takes effect immediately (`403 Forbidden`) because access is checked live against `student-service` on every request.

### ADR-011: Immutable Grade Change Auditing & LGPD Data Minimization
- **Grade auditing**: `GradeHistory` in `grade-service` records `actorUserId`, `actorEmail`, and `actorRole` directly from the verified `SecurityContext` on every grade creation and update — never accepted from the HTTP request payload.
- **Data minimization (LGPD Art. 14)**: `Student` records in `student-service` are projected through role-aware views:
  - `MANAGER`: full student record (including `cpf`).
  - `TEACHER`: `cpf` redacted (`null`) to prevent unnecessary PII exposure.
  - `STUDENT` (own profile only) and `GUARDIAN` (linked active dependents only): `cpf` masked (`***.***.***-XX`) and access to unrelated students or other guardians' contact details denied (`403 Forbidden`).

---

## 2. Roles and Authorization Matrix

| Resource / Action | `MANAGER` | `TEACHER` | `STUDENT` | `GUARDIAN` | Unauthenticated |
| --- | --- | --- | --- | --- | --- |
| `POST /auth/login` | Allowed | Allowed | Allowed | Allowed | Allowed |
| `POST /auth/login`, `/auth/refresh`, `/auth/logout`, `/auth/activate`, `/auth/password/forgot`, `/auth/password/reset` | Public | Public | Public | Public | Public |
| `POST /auth/password/change`, `POST /auth/logout-all` | Own account | Own account | Own account | Own account | `401` |
| `GET /auth/me` | Own profile | Own profile | Own profile | Own profile | `401` |
| `GET/POST/PATCH /auth/users/**` (incl. `/invite`, `/link`, `/deactivate`) | Allowed | `403` | `403` | `403` | `401` |
| `GET /students` | All (full PII) | All (`cpf` redacted) | Own only (masked `cpf`) | Active dependents only (masked `cpf`) | `401` |
| `GET /students/{id}` | Any (full PII) | Any (`cpf` redacted) | Own only, else `403` | Active dependent only, else `403` | `401` |
| `GET /students/search` | Allowed | `403` | `403` | `403` | `401` |
| `POST/PUT/DELETE /students/**` | Allowed | `403` | `403` | `403` | `401` |
| `GET /guardians/me/students` | `403` | `403` | `403` | Own active dependents | `401` |
| `GET/POST/PUT/DELETE /guardians/**`, `/guardian-relationships/**` | Allowed | `403` | `403` | `403` | `401` |
| `GET /classrooms`, `/subjects`, `/academic-periods`, `/teaching-assignments` | Allowed | Allowed | Allowed (read-only) | Allowed (read-only) | `401` |
| `GET /teachers/me/assignments` | `403` | Own active assignments | `403` | `403` | `401` |
| `POST/PUT/PATCH/DELETE` classrooms, subjects, periods, teachers, assignments, enrollments | Allowed | `403` | `403` | `403` | `401` |
| `GET /enrollments/**` | All | All (or assigned) | Own student only, else `403` | Active dependents only, else `403` | `401` |
| `GET /activities/**` | Allowed | Allowed | Allowed (published/read-only) | Allowed (published/read-only) | `401` |
| `POST/PUT/PATCH/DELETE /activities/**` | Allowed | Assigned classroom/subject/period only, else `403` | `403` | `403` | `401` |
| `POST/PUT /grading-policies/**` | Allowed | `403` | `403` | `403` | `401` |
| `POST/PUT /grades/**` | Allowed | Assigned classroom/subject/period only; creation also requires valid student enrollment, else `403` | `403` | `403` | `401` |
| `GET /grades/student/{studentId}`, `/average`, `/report-cards/student/{studentId}` | Any (`publishedOnly` optional) | Allowed (assigned scope) | Own only (`publishedOnly=true` forced), else `403` | Active dependent only (`publishedOnly=true` forced), else `403` | `401` |
| `GET /grades/{id}/history`, `/grades/student/{studentId}/history` | Allowed | Allowed (assigned scope) | `403` | `403` | `401` |
| `POST /grades/batch` (`207 Multi-Status`) | Allowed | Assigned classroom/subject/period only, else per-item `403` | `403` | `403` | `401` |
| `GET /calendar-events/**`, `/bncc-skills/**` | Allowed | Allowed | Allowed (read-only) | Allowed (read-only) | `401` |
| `POST/PUT/PATCH/DELETE /calendar-events/**`, `/bncc-skills/**` | Allowed | `403` | `403` | `403` | `401` |
| `GET /attendance/**` | Allowed | Assigned classes | Own student only, else `403` | Active dependents only, else `403` | `401` |
| `POST/PUT /attendance/**` | Allowed | Assigned classes (blocked when diary closed) | `403` | `403` | `401` |
| `GET/POST/PUT/DELETE /lesson-journals/**`, `/teaching-plans/**`, `/diary-closures/**` | Allowed (incl. reopen/close) | Assigned classes (`submit`, draft plans, own journals) | `403` | `403` | `401` |
| `GET /reports/assignments/**` (diary preview & CSV/HTML export) | Allowed | Assigned classes only, else `403` | `403` | `403` | `401` |
| `GET /reports/supervision/**` (read-only school supervision) | Allowed | `403` | `403` | `403` | `401` |
| `GET /analytics/overview`, `/analytics/data-quality` | Allowed | Assigned classes | `403` | `403` | `401` |
| `GET /analytics/students/{studentId}/trends` | Any | Assigned scope | Own only, else `403` | Active dependent only, else `403` | `401` |
| `GET/PATCH /notifications/**` | All staff/own | Own/staff scope | Own published only (`DRAFT` hidden) | Active dependents published only (`403` if revoked) | `401` |

---

## 3. JWT Claims Contract

```json
{
  "sub": "1",
  "email": "teacher@edutrack.local",
  "name": "Prof. Helena Costa",
  "role": "TEACHER",
  "linkedEntityId": 1,
  "schoolCode": "ESC-01",
  "iss": "edutrack-identity-service",
  "iat": 1766490000,
  "exp": 1766490900
}
```

- `sub` is the immutable string ID of `UserAccount` in `identity_db`.
- `linkedEntityId` is an optional numeric correlation ID (`studentId`, `teacherId`, or `guardianId`) maintained by `MANAGER` accounts when provisioning academic users.
- `schoolCode` is an optional uppercase school isolation claim (see [ADR 0004](adr/0004-multi-school-isolation.md)): `null` for network-wide administrators, populated for school-scoped managers and staff.
- OpenAPI endpoints (`/v3/api-docs/**`, `/swagger-ui/**`) remain accessible for contract inspection and declare a `bearerAuth` HTTP Bearer scheme.
- All 6 domain services permit `DispatcherType.ERROR` so unexpected internal server exceptions are never masked as `401 Unauthorized`.

## 4. Development and Production Boundaries (Updated in Sprint 25)

- **Profile separation (`#69`)**: All 7 services ship explicit `application-staging.properties` and `application-prod.properties` profiles (`show-sql=false`, externalized secrets, HTTPS CORS). `ProductionSecurityProfileGuard` fails fast on boot if `prod`/`staging` uses the development default JWT secret, enables demo user seeding in `prod`, or permits `localhost`/`*` CORS in `prod`. Client production builds (`VITE_ENABLE_DEMO_ACCOUNTS=false`, `EXPO_PUBLIC_ENABLE_DEMO_ACCOUNTS=false`) strip demo credentials from bundles.
- **Session lifecycle & revocation (`#66`, `#67`)**: `identity-service` enforces strong password rules on activation/change/reset, stores activation/reset/refresh tokens hashed (`SHA-256`), rotates refresh tokens with family-wide reuse detection, and revokes sessions immediately on logout, password rotation, or account deactivation (see [ADR 0003](adr/0003-session-and-revocation-strategy.md)). Guardian-link revocation continues to be checked live against `student-service`.
- **Multi-school isolation (`#68`)**: Formalized in [ADR 0004](adr/0004-multi-school-isolation.md) with `schoolCode` claim issuance ready in `identity-service` and incremental enforcement planned ahead of multi-school network workflows (`#142`, `#148`).
