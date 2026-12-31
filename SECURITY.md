# Security Policy

## Supported Versions

EduTrack Microservices is currently in pre-1.0 development (`v0.9.x-beta` baseline). Security fixes are applied to the default branch:

| Version / Branch | Supported |
| --- | --- |
| `main` | Yes |
| Historical feature branches | No |

---

## Reporting a Vulnerability

**Please do not report security vulnerabilities through public GitHub issues.**

Instead, report vulnerabilities privately through GitHub Security Advisories:

- **Private disclosure URL:** https://github.com/telicoscience/EduTrack-Microservices/security/advisories/new

Please include:
1. Affected service or client (`identity-service`, `student-service`, `classroom-service`, `activity-service`, `grade-service`, `notification-service`, `api-gateway`, `frontend`, or `mobile`).
2. Clear reproduction steps or proof-of-concept using **synthetic data only**.
3. Potential impact (e.g., RBAC bypass, token exposure, PII leakage, injection).
4. Any suggested remediation or mitigation.

### Expected Response Timelines
- **Initial acknowledgement:** within 72 hours.
- **Triage & severity classification:** within 7 calendar days.
- **Fix & coordinated disclosure:** prioritized immediately for Critical/High findings before public release notes.

---

## Security Controls & Operational Boundaries

- **Environment isolation (`#69`)**: Use `--spring.profiles.active=prod` (or `staging`) outside local development. `ProductionSecurityProfileGuard` fails fast if `APP_JWT_SECRET` is missing/default, if demo account seeding is enabled in `prod`, or if `APP_CORS_ALLOWED_ORIGINS` contains non-HTTPS or localhost origins in `prod`.
- **Synthetic data policy**: Local HTTP development and public demos must use **synthetic data only**. Never commit `.env` files, private TLS keys, or real personal data of students, guardians, or teachers.
- **Account & session safeguards (`#66`, `#67`, `#71`)**:
  - Passwords hashed with BCrypt; minimum complexity enforced on activation, change, and reset.
  - Activation, password-reset, and refresh tokens are stored hashed (`SHA-256`) and expire automatically.
  - Refresh tokens rotate on use with family-wide reuse detection and immediate revocation on logout, password change/reset, or account deactivation.
  - `POST /auth/login` enforces temporary account lockout (`429 Too Many Requests` with `Retry-After`) after successive failed attempts (default: 5 attempts / 300s window).
- **LGPD & legal disclaimer**: Technical controls in this repository do not substitute qualified legal or institutional DPO review prior to onboarding real school data (see `docs/privacy-roadmap.md`).

---

## Administrative & Security Audit Events

`identity-service` emits structured `[SECURITY_AUDIT]` events (using masked emails and zero passwords/tokens) for:
- `USER_CREATED`
- `USER_INVITED`
- `ACCOUNT_ACTIVATED`
- `PASSWORD_CHANGED`
- `PASSWORD_RESET_COMPLETED`
- `USER_LINK_UPDATED`
- `USER_DEACTIVATED`
- `SESSION_REVOKED`
- `SESSION_REUSE_DETECTED`
- `LOGIN_LOCKED`

`grade-service` records immutable `GradeHistory` entries with `actorUserId`, `actorEmail`, and `actorRole`, and `classroom-service` audits `ClassDiaryClosure` submit/close/reopen actions with mandatory justification on reopen.

---

## Incident Response Baseline

1. **Contain**: Rotate compromised `APP_JWT_SECRET`, revoke affected sessions (`POST /auth/logout-all`) or deactivate compromised accounts (`PATCH /auth/users/{id}/deactivate`).
2. **Assess**: Inspect `[SECURITY_AUDIT]`, `GradeHistory`, and gateway `X-Correlation-Id` logs without exposing raw PII.
3. **Remediate**: Patch root cause with an automated regression test before redeploying.
4. **Notify & Review**: Follow institutional/DPO legal notification duties (e.g., LGPD Art. 48) if real personal data was affected, and complete a blameless post-mortem (Sprint 27 `#84`).
