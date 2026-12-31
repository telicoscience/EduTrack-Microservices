# EduTrack — Security Roadmap (Sprint 25)

> **Parent Epic:** [#46 — Sprint 25: Identity, Security & Privacy](https://github.com/telicoscience/EduTrack-Microservices/issues/46) | **Milestone:** [Milestone 2](https://github.com/telicoscience/EduTrack-Microservices/milestone/2) | **Priority:** `P0`  
> **Status:** **Implemented and verified on `main` (2026-12-31)** — all 6 Sprint 25 tasks (`#66`–`#71`) completed with automated tests, ADR 0003, ADR 0004, `SECURITY.md`, and LGPD column inventory. Remaining Phase-2 multi-school query enforcement (`#142`, `#148`) and cloud KMS/Secrets Manager integration (Sprint 26 `#73`) remain explicitly scheduled.

---

## 1. Current Implementation (Verified on `main`)

- **Authentication (`identity-service`, `:8085`)**: Stateless HS256 JWT issuance (`POST /auth/login`), BCrypt password hashing, 4 roles (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN`).
- **Authorization**: Server-side RBAC and resource-ownership enforcement across `student-service`, `classroom-service`, `activity-service`, `grade-service`, and `notification-service`; `Authorization: Bearer` propagated transparently through `api-gateway` (`:8080`).
- **Auditability & Edge**: Actor-attributed `GradeHistory`, shared-device memory-only session option in EduTrack Web (`LoginPage.jsx` + `client.js`), HSTS and security headers in `api-gateway` / Nginx config (`deploy/nginx/edutrack-https.conf`).

### Verified Security Limitations (Blocking Real-Data Deployment)
1. **Unconditional demo provisioning**: `IdentityBootstrapInitializer.java` seeds 4 accounts with known passwords (`Manager123!`, `Teacher123!`, `Student123!`, `Guardian123!`) on every startup regardless of Spring profile.
2. **Embedded fallback signing secret**: Service `application.properties` files provide a default local fallback for `APP_JWT_SECRET` instead of failing fast in staging/production.
3. **Demo credentials in client UI**: `frontend/src/pages/LoginPage.jsx` and `mobile/src/screens/LoginScreen.js` expose demo-account helper shortcuts that must never ship in production bundles.
4. **Incomplete account & session lifecycle**: No invitation/activation flow, no password change or expiring password reset, no refresh-token rotation, and no immediate JWT revocation when an account is deactivated.
5. **Single-school boundary enforcement**: `Classroom.schoolCode` exists, but multi-school isolation is not yet enforced systematically across all endpoints and queries.
6. **Missing security governance files**: No `SECURITY.md`, vulnerability reporting channel, rate-limiting/lockout baseline, or standardized administrative audit event catalog.

---

## 2. Planned Security Workstreams (Sprint 25)

| Workstream | Issue | Priority | SP | Key Deliverables |
| --- | --- | --- | --- | --- |
| **Account Lifecycle** | [#66](https://github.com/telicoscience/EduTrack-Microservices/issues/66) | P0 | 8 | Secure invite tokens, activation workflow, authenticated password change, expiring single-use password reset, deactivation blocking |
| **Session Management** | [#67](https://github.com/telicoscience/EduTrack-Microservices/issues/67) | P0 | 8 | Short-lived access JWT review, session renewal policy, immediate revocation strategy for deactivated accounts/logout, secure web/mobile token storage ADR |
| **Authorization & School Isolation** | [#68](https://github.com/telicoscience/EduTrack-Microservices/issues/68) | P0 | 5 | Exhaustive role matrix verification (manager, teacher assignment, student self-scope, active guardian links), multi-school isolation specification & regression test suite |
| **Environment Profile Separation** | [#69](https://github.com/telicoscience/EduTrack-Microservices/issues/69) | P0 | 5 | Strict `local`/`test`/`staging`/`prod` Spring & client profiles, `@Profile("local")` demo seeder, fail-fast secret validation, strict CORS allowlists, HTTPS validation |
| **Privacy & LGPD Readiness** | [#70](https://github.com/telicoscience/EduTrack-Microservices/issues/70) | P0 | 5 | Detailed in [docs/privacy-roadmap.md](privacy-roadmap.md) |
| **Security Governance** | [#71](https://github.com/telicoscience/EduTrack-Microservices/issues/71) | P1 | 3 | `SECURITY.md`, vulnerability disclosure workflow, defensive auth safeguards (login throttling/lockout evaluation), administrative audit event taxonomy, incident response checklist |

---

## 3. Dependency & Gate Rules

- **Environment separation (`#69`) is a mandatory prerequisite** before deploying any public demonstration (`#75`) or enabling account lifecycle / session revocation in staging (`#66`, `#67`).
- **Automated security regressions**: Every authorization boundary and profile safeguard must be verified by automated integration tests (`401` vs `403` distinction preserved; `DispatcherType.ERROR` never masking 500s as `401`).
- **Pending decisions requiring ADRs**:
  - Refresh-token storage vs server-side revocation list (Redis vs `identity_db` token table) in `#67`.
  - Multi-school isolation strategy (strict `schoolCode` claim in JWT + query scoping vs separate school-admin role) in `#68`.
