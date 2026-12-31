# EduTrack — Dependency Health & Audit Baseline (Sprint 24 / #63)

> **Audit Date:** 2026-12-31  
> **Scope:** Direct inspection of all 7 Maven services (`*/pom.xml`), `frontend/package-lock.json`, and `mobile/package-lock.json`.  
> **Policy:** Production and development findings are strictly separated; `npm audit fix --force` is never executed blindly to avoid breaking major upgrades.

---

## 1. Backend Maven Inventory (All 7 Services Aligned)

| Component | Java Version | Spring Boot Parent | Notable Managed Frameworks | Alignment Status |
| --- | --- | --- | --- | --- |
| `identity-service` | 21 | `3.5.15` | Spring Security, JJWT, Spring Data JPA, SpringDoc OpenAPI | Aligned |
| `student-service` | 21 | `3.5.15` | Spring Security, JJWT, Spring Data JPA, Spring AMQP, SpringDoc | Aligned |
| `classroom-service` | 21 | `3.5.15` | Spring Security, JJWT, Spring Data JPA, SpringDoc | Aligned |
| `activity-service` | 21 | `3.5.15` | Spring Security, JJWT, Spring Data JPA, Spring AMQP, SpringDoc | Aligned |
| `grade-service` | 21 | `3.5.15` | Spring Security, JJWT, Spring Data JPA, Spring AMQP, SpringDoc | Aligned |
| `notification-service` | 21 | `3.5.15` | Spring Security, JJWT, Spring Data JPA, Spring AMQP, SpringDoc | Aligned |
| `api-gateway` | 21 | `3.5.15` | Spring Cloud `2025.0.0` (Gateway Server WebMVC), Actuator | Aligned |

All 7 backend modules share the same Java 21 LTS and Spring Boot `3.5.15` baseline. Weekly Dependabot monitoring is enabled in `.github/dependabot.yml`.

---

## 2. Frontend (`frontend/`) npm Audit Baseline

Commands executed strictly inside `frontend/`:
- `npm audit --omit=dev --json` (runtime production bundle dependencies)
- `npm audit --json` (full tree including dev/build/test tooling)

| Scope | Critical | High | Moderate | Low | Total | Packages & Assessment |
| --- | --- | --- | --- | --- | --- | --- |
| **Production (`--omit=dev`)** | **0** | **1** | **1** | **0** | **2** | `react-router-dom` / `react-router` (client-side SPA routing — no SSR/server mode used in EduTrack Web; monitor via Dependabot minor/patch PR) |
| **Development (`devDependencies`)** | **2** | **6** | **5** | **0** | **13** | `vite` (dev-server/bundler only, not exposed in production Nginx static bundle), `cross-spawn` (transitive CLI tooling), `eslint`, `postcss`, `browserslist`, `zod`, `minimatch`, `brace-expansion`, `nanoid`, `source-map-js`, `semver` |

- **Accepted temporary risk & action plan**: Zero critical vulnerabilities affect the production browser bundle. Dev-only advisories (`vite`, `cross-spawn`, `eslint`) are mitigated by running Vite exclusively on localhost during development and shipping compiled static assets via Nginx in Docker (`frontend/Dockerfile`); Dependabot will propose controlled patch/minor PRs tested against `npm run lint && npm test && npm run build`.

---

## 3. Mobile (`mobile/`) npm Audit Baseline

Commands executed strictly inside `mobile/`:
- `npm audit --omit=dev --json`
- `npm audit --json`

| Scope | Critical | High | Moderate | Low | Total | Packages & Assessment |
| --- | --- | --- | --- | --- | --- | --- |
| **Production (`--omit=dev`)** | **0** | **1** | **3** | **0** | **4** | `expo`, `@expo/fingerprint`, `node-forge` (transitive Expo CLI/build tooling), `minimatch` |
| **Deprecated warnings** | — | — | — | — | — | `eslint@9.39.5` (pinned via `eslint-config-expo ~58.0.4`; upgrading to ESLint 10 requires compatible `eslint-config-expo` release) |

- **Accepted temporary risk & action plan**: All 4 advisories live in Expo SDK build/CLI transitive dependencies rather than runtime mobile network/auth code. Upgrading Expo SDK majors blindly breaks React Native compatibility; updates are tracked cleanly through Dependabot weekly grouped PRs validated by `npm run lint && npm test`.

---

## 4. Deterministic Recovery Procedure (`scripts/edutrack.sh sync-deps`)

Whenever `git pull` updates `frontend/package-lock.json` or `mobile/package-lock.json`:
```bash
./scripts/edutrack.sh sync-deps
```
`sync_npm_deps` compares the SHA-256 hash of `package-lock.json` against `node_modules/.edutrack-lock.sha256` and runs `npm ci` **only** when dependencies actually changed — eliminating stale `node_modules` errors (such as missing `eslint` or font packages) without slow redundant installs.
