# Blameless Post-Mortem: GitHub Actions CI Outage Caused by Maven Central HTTP 429 Rate Limiting

## Metadata
- **Incident Title:** Transient Maven Central HTTP 429 Rate-Limit Failures Blocking EduTrack Backend CI Matrix
- **Incident Period:** December 2026 (Development Cycle I -> Cycle II transition)
- **Severity:** `SEV2` (Engineering delivery / CI pipeline degradation; zero runtime impact on application users)
- **Incident Commander:** Project Owner (with SRE review in Sprint 24 & Sprint 27)
- **Related Issues / Commits:** [#61 — Task 24.6 CI Reliability](https://github.com/telicoscience/EduTrack-Microservices/issues/61), [#84 — Task 27.7 Alerting, Runbooks & Post-Mortems](https://github.com/telicoscience/EduTrack-Microservices/issues/84)

---

## 1. Executive Summary
During parallel backend CI runs across all 7 Java microservices (`identity`, `student`, `classroom`, `activity`, `grade`, `notification`, `api-gateway`), GitHub Actions runners hit Maven Central (`repo.maven.apache.org`) simultaneously without concurrency throttling or bounded retries. Maven Central returned `HTTP 429 Too Many Requests`, causing deterministic-looking red builds during dependency resolution before any application tests executed. The incident was resolved systematically in Sprint 24 (`#61`) by capping matrix parallelism (`max-parallel: 4`), preserving Maven cache hits, separating dependency resolution (`dependency:go-offline`) from test execution (`./mvnw test`), and adding bounded exponential-backoff retries exclusively for transient registry errors.

## 2. User & Operational Impact
- **Affected Pipelines:** `.github/workflows/ci.yml` (`backend-tests` and `testcontainers-integration` matrices).
- **Affected Users:** Development workflow only; zero impact on student/teacher data or runtime services.
- **Data Loss / Privacy Impact:** None.
- **Engineering Cost:** Repeated manual CI reruns and delayed merge confidence while distinguishing transient registry rate-limiting from real code regressions.

## 3. Timeline (Reconstructed from Cycle I/II Engineering Logs)
| Stage | Event / Action |
| --- | --- |
| T+0 | All 7 Spring Boot backend jobs triggered concurrently on `push` / `pull_request` with unthrottled matrix parallelism. |
| T+2m | Multiple Maven jobs simultaneously queried Maven Central on cold/partial caches; Maven Central responded with `status code: 429 Too Many Requests`. |
| T+5m | CI failed during plugin/artifact download; initial failure banner looked identical to a test failure until inspecting raw logs. |
| Remediation (Sprint 24 `#61`) | Separated `dependency:go-offline` (with bounded 3-attempt exponential backoff: 10s -> 30s on HTTP 429/503/connection reset) from deterministic `./mvnw -B -ntp test` (zero retries on test failures) and capped `max-parallel: 4` (3 for Testcontainers). |
| Verification | Subsequent CI runs across Sprints 24, 25, 26, 28, 29, 30 achieved consistent 17/17 green builds with clear diagnostic separation between dependency resolution and test execution. |

## 4. Root Cause & Contributing Factors
- **Direct Technical Cause:** Simultaneous unthrottled Maven artifact downloads from shared GitHub-hosted runner IP pools triggered Maven Central's HTTP 429 rate limiter.
- **Contributing Systemic Factors:**
  1. All 7 backend jobs + 6 Testcontainers jobs ran without `max-parallel` caps, creating burst traffic against the upstream registry.
  2. Dependency download and test execution occurred inside a single `./mvnw test` step, obscuring whether a failure was an external network outage or a code bug.
  3. No bounded retry/backoff existed for transient HTTP `429`/`503` responses during `dependency:go-offline`.

## 5. What Went Well
- GitHub Actions logs preserved exact HTTP 429 diagnostics, allowing fast root-cause attribution.
- Maven wrapper (`./mvnw`) ensured reproducible Maven versions across every service.
- Fixing the issue in Sprint 24 deliberately avoided retrying unit/integration tests themselves, preventing flaky tests from being silently masked.

## 6. What Could Be Improved / Where We Got Lucky
- Early CI lacked explicit `concurrency` cancellation on feature branches, wasting runner quota and amplifying registry bursts when pushing rapid commits.
- We should continuously monitor CI dependency step warnings (`::warning::Transient Maven registry failure`) so recurring upstream instability triggers evaluating a dependency mirror or cache warm-up.

## 7. Action Items
| Action Item | Type | Owner | Tracking Issue | Status |
| --- | --- | --- | --- | --- |
| Cap backend matrix parallelism (`max-parallel: 4` / `3`) and enable branch `concurrency` cancellation | Prevent | Project Owner | `#61` | Done (Sprint 24) |
| Split `dependency:go-offline` with bounded exponential backoff (10s, 30s) for HTTP 429/503 only; keep `./mvnw test` zero-retry | Mitigate / Detect | Project Owner | `#61` | Done (Sprint 24) |
| Emit explicit GitHub Actions `::warning::` / `::error::` annotations separating registry failures from test failures | Detect | Project Owner | `#61` | Done (Sprint 24) |
| Publish this blameless post-mortem as EduTrack's reference SRE learning case | Prevent (Process) | Project Owner | `#84` | Done (Sprint 27) |
