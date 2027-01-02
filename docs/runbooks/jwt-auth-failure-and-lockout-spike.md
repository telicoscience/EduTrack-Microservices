# Runbook: JWT Authentication Failures & Account Lockout Spike

**Alerts:** `EduTrackAuthLockoutSpike` (SEV2), widespread HTTP `401 Unauthorized` across domain services (Issue `#44` failure class).  
**Affected Components:** `identity-service` (`:8085`), `api-gateway` (`:8080`), all 5 JWT-verifying domain services.

## 1. Symptoms
- Signed-in teachers or students see `Authentication required` (HTTP `401`) on specific downstream modules (e.g., Attendance or Grades) immediately after login succeeds on `identity-service`.
- `edutrack_auth_logins_total{outcome="locked"}` spikes (`>= 5` in 5 minutes) due to credential stuffing or a client retry bug.

## 2. Immediate Triage
1. **Verify `APP_JWT_SECRET` parity across all 6 domain services** (never print raw secret values — compare SHA-256 fingerprints only!):
   ```bash
   for c in edutrack-identity-service edutrack-student-service edutrack-classroom-service edutrack-activity-service edutrack-grade-service edutrack-notification-service; do
     fp="$(docker exec "$c" sh -c 'printf "%s" "$APP_JWT_SECRET" | sha256sum | cut -c1-12' 2>/dev/null || echo unavailable)"
     echo "${c}: jwt_secret_sha256_prefix=${fp}"
   done
   ```
   All 6 fingerprints MUST match identically. A mismatch causes tokens minted by `identity-service` to fail signature validation (`401`) on downstream services.
2. **Distinguish `401` (authentication) vs `403` (authorization):** Check Loki logs filtered by `correlationId` to see whether `JwtAuthenticationFilter` rejected the token (`401`) or RBAC/ownership policy denied the action (`403`).
3. **Check `identity-service` lockout logs:** Look for `LOGIN_LOCKED` audit entries (emails are automatically redacted by `StructuredJsonLogLayout`).

## 3. Mitigation & Recovery
- **JWT secret drift:** Align `APP_JWT_SECRET` in the environment secret store / `.env` and restart mismatched services. Rotate secrets cleanly via planned maintenance window if exposure is suspected.
- **Brute-force spike:** Lockout policy (`5` failed attempts -> `300s` lockout) protects accounts automatically; inspect edge Nginx access logs for offending source IPs and apply edge rate-limiting.
- **Client retry bug:** Confirm frontend/mobile is not retrying `401` responses in an infinite loop without clearing expired tokens.

## 4. Verification
- Authenticated smoke login (`POST /api/auth/login`) returns `200` and subsequent `GET /api/students` / `GET /api/classrooms` / `GET /api/grades` requests return `200` (or expected `403` for unauthorized roles, never spurious `401`).
- `edutrack_auth_logins_total{outcome="locked"}` rate returns to baseline (`0`).
