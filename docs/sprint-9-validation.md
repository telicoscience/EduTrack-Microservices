# Sprint 9 — Validation evidence (2026-12-23, America/Fortaleza)

## Scope

Reviewed merged PR #27 (merge `701ba517`) and main `4e19e06`. Corrected two Grade Service authorization inconsistencies using existing REST contracts and security policies. No mobile implementation, new authentication architecture, database migration, or change to the manager's permissions.

## Reproduction and corrections

| Regression | Before correction | After correction |
| --- | --- | --- |
| Teacher report card and average scope | Regression test expected 1 authorized subject, received 2. | Filter grades using the existing GradeAccessPolicy before aggregation; only assigned subject/grades contribute to totals. |
| Teacher grade entry for unrelated student | Regression test expected HTTP 403, received 201. | Verify an enrollment in the activity's class and period, accepting ACTIVE/TRANSFERRED/COMPLETED but excluding CANCELLED/missing enrollment. Fail closed on registry outage (503). |

Commits: `0803348` (report-card and average scope), `25e8492` (student enrollment authorization). Added three tests (two HTTP integration scenarios and one REST-client scenario), including failed-registry handling and no persisted grade/history on denied requests.

## Executed regressions

| Suite | Tests | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| Identity Service | 6 | 0 | 0 | 0 |
| Student Service | 24 | 0 | 0 | 0 |
| Classroom Service | 57 | 0 | 0 | 0 |
| Activity Service | 18 | 0 | 0 | 0 |
| Grade Service | 18 | 0 | 0 | 0 |
| Frontend API client | 8 | 0 | 0 | 0 |
| **Total** | **131** | **0** | **0** | **0** |

Frontend: `npm ci`, `npm run lint`, `npm test`, and `npm run build` succeeded. Five backend suites ran with Maven 3.9.15 and Java 21, H2 in PostgreSQL compatibility mode. The review environment lacked the JDK's `ct.sym` file and did not support Mockito self-attachment; tests used Maven `-Dmaven.compiler.release= -Dmaven.compiler.source=21 -Dmaven.compiler.target=21` and the Mockito Java agent. These are environment-only switches; the repository POMs are unchanged. Earlier environment failures were resolved and all complete suites were rerun successfully.

To reproduce in a full JDK 21 environment:

```bash
(cd identity-service && ./mvnw test)
(cd student-service && ./mvnw test)
(cd classroom-service && ./mvnw test)
(cd activity-service && ./mvnw test)
(cd grade-service && ./mvnw test)
(cd frontend && npm ci && npm run lint && npm test && npm run build)
```

## Live integration

Started all five services bound to loopback with separate temporary in-memory H2 databases and synthetic identities. Ran 28 HTTP requests, including:

| Operation | Observed |
| --- | --- |
| Incorrect login / successful manager and teacher logins | 401 / 200 |
| Student list without token | 401 |
| Teacher's student read with CPF redacted / forbidden creation | 200 / 403 |
| Manager creates class, subject, academic period, teacher, assignment and enrollment | 200 or 201 according to controller contract |
| Teacher creates activity in assigned class | 201 |
| Teacher attempts grade creation for unrelated student / enrolled student | 403 / 201 |
| Teacher attempts grade creation in unrelated assignment | 403 |
| Manager sees both subjects; teacher sees only assigned subject | 200; manager average 5, teacher average 8 |
| Teacher requests average for unassigned subject | 200 with null average and zero visible grades |
| Assignment deactivation and teacher reload | 200; empty visible report/average |

All assertions passed. Temporary processes stopped and databases were in memory only.

## Outstanding environmental verification and production readiness

The Playwright install could not obtain Chromium in the available environment (download blocked). Browser E2E was not executed. PostgreSQL/Docker were not available for a real database run; H2 results are not PostgreSQL evidence. Run the existing browser scenarios locally with disposable databases as documented in the frontend README.

The Sprint 9 issue's four tasks (authentication; resource/role authorization within the documented development model; grade audit/data minimization; unauthorized-access tests) have implementation and automated/live development evidence. Production rollout requires the explicitly deferred HTTPS/secret management and demo-account hardening; already-issued JWTs expire rather than being instantly revoked by account deactivation. Continue using only synthetic data. Next planned sprint: Sprint 10 (Boletim+ Mobile).
