# ADR 0003 — Session Management, JWT Lifetime & Revocation Strategy

- **Status:** Accepted (Sprint 25 — Issue [#67](https://github.com/telicoscience/EduTrack-Microservices/issues/67))
- **Date:** 2026-12-31
- **Deciders:** EduTrack Architecture & Security Track

---

## 1. Context

`identity-service` originally issued stateless HS256 JWTs with a 3,600-second (1-hour) TTL and no refresh or revocation mechanism. Consequently:
1. Deactivating a compromised or offboarded account did not invalidate an already-issued JWT until it expired up to 1 hour later.
2. Signing out only deleted client-side state without invalidating server-side session authority.
3. Shared school computers risked leaving tokens or grade drafts in browser `localStorage` if not explicitly guarded.

---

## 2. Options Considered

1. **Pure Stateless JWT (status quo)**: Zero database lookups on domain services, but unacceptable 60-minute revocation window and no session rotation.
2. **Synchronous Per-Request Introspection (every domain service calls `identity-service` or shared Redis on every request)**: Immediate global revocation, but introduces a runtime single point of failure, higher latency on every API call, and additional infrastructure (Redis) before demonstrated scale.
3. **Short-Lived Stateless Access JWT + Rotating Server-Side Refresh Sessions (Chosen)**:
   - Access JWTs remain cryptographically verified locally by domain services (zero extra hop per read/write), with a **15-minute (900s) TTL in `staging`/`prod`** (configurable via `APP_JWT_EXPIRATION_SECONDS`).
   - `identity-service` persists hashed (`SHA-256`) rotating refresh tokens grouped by `familyId` in `refresh_sessions`.
   - `POST /auth/refresh` rotates the refresh token on every use, checks `UserAccount.active`, and **detects replay**: reusing an already-rotated/revoked refresh token revokes the **entire session family** immediately (`401`).
   - `POST /auth/logout`, `POST /auth/logout-all`, `POST /auth/password/change`, `POST /auth/password/reset`, and `PATCH /auth/users/{id}/deactivate` immediately revoke all active refresh sessions and advance `tokensValidAfter`, causing `identity-service` endpoints and all subsequent renewals to fail immediately with `401`.

---

## 3. Client Storage Hardening

- **EduTrack Web (`frontend/`)**:
  - Supports **Shared Computer Mode** (`sharedDevice: true`), keeping `accessToken`, `refreshToken`, `user`, and grade drafts strictly in memory (`0` writes to `localStorage`).
  - Logout calls `POST /auth/logout` (best-effort) and synchronously clears `accessToken`, `refreshToken`, `user`, and all `edutrack_grade_draft:*` keys from `localStorage`.
  - Future migration to `HttpOnly; Secure; SameSite=Strict` refresh cookies at `api-gateway` remains straightforward because refresh logic is isolated inside `authApi.js` / `client.js`.
- **Boletim+ Mobile (`mobile/`)**:
  - Native mobile offline sprint (Sprint 32 `#109`) will persist tokens in OS-backed `expo-secure-store` and clear all local caches synchronously on logout or account switch.

---

## 4. Consequences & Bounded Revocation SLA

- **Immediate revocation (`0s`)** on `identity-service` (`/auth/me`, `/auth/refresh`, `/auth/password/change`) and on guardian revocation checks (which `grade-service` and `notification-service` already verify against `student-service`).
- **Bounded worst-case window (`<= 15 minutes` in `prod`)** for already-issued access tokens hitting stateless domain services without adding Redis or a synchronous introspection bottleneck.
- If a future regulatory requirement demands `< 5s` global revocation across all 6 domain services, a lightweight `user.deactivated` RabbitMQ event can push revoked `userId`s into short-lived in-memory caches in each domain service without changing this client contract.
