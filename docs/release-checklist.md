# EduTrack — Release Checklist & Demonstration Playbook

> **Policy:** No release tag (`v0.9.0-beta`, `v1.0.0-rc.1`) may be published automatically. Every gate below must be verified and approved by the project owner.

---

## 1. Semantic Versioning Rules

- **`0.x.y-beta` (Pre-1.0 Development Baseline)**: Functional platform verified locally with synthetic data; production security/backup/cloud gates still in progress (`v0.9.0-beta` targets end of Sprint 24).
- **`1.0.0-rc.x` (Release Candidate)**: Security profile separation, LGPD governance, encrypted backups + tested restores, observability, real-DB Testcontainers, E2E CI, k6 baseline, and controlled synthetic pilot validated (targets end of Sprint 34).
- **`MAJOR.MINOR.PATCH`**: Breaking REST/event contract change increments `MAJOR`; backward-compatible features increment `MINOR`; bug/security fixes increment `PATCH`.

---

## 2. Pre-Release Checklist — `v0.9.0-beta` (Sprint 24 Exit Gate)

- [x] Repository root clean (obsolete `teste-e2e.sh` removed, `testes.md` archived under `docs/labs/api-and-sql-lab.md`)
- [x] All internal Markdown links verified (`0` broken local links across `README.md` and `docs/**/*.md`)
- [x] `scripts/edutrack.sh` hardened with safe arithmetic, PID/PGID ownership checks, deterministic npm sync (`sync-deps`), and passing `scripts/test-edutrack.sh` (`7/7`)
- [x] All 7 backend test suites passing (`identity`, `student`, `classroom`, `activity`, `grade`, `notification`, `api-gateway`)
- [x] `frontend`: `npm run lint`, `npm test` (`35/35`), and `npm run build` passing
- [x] `mobile`: `npm run lint` (`expo lint`) and `npm test` (`13/13`) passing
- [x] `.github/dependabot.yml` configured and `docs/dependency-health.md` recorded (prod vs dev separated)
- [x] `.github/workflows/ci.yml` passing on `main` (including ShellCheck, launcher tests, mobile lint, and Docker Compose validation)
- [x] `CHANGELOG.md` created and GitHub repository About/topics updated
- [ ] **Owner sign-off** to tag and publish `v0.9.0-beta` (`git tag -a v0.9.0-beta -m "Release v0.9.0-beta" && git push origin v0.9.0-beta`)

---

## 3. Reproducible Local Demonstration Scenario (Synthetic Data Only)

```bash
# 1. Synchronize frontend & mobile dependencies deterministically
./scripts/edutrack.sh sync-deps

# 2. Start all 6 PostgreSQL DBs, RabbitMQ, 7 microservices, Web, Mobile & seed synthetic data
./scripts/edutrack.sh start --seed

# 3. Verify all services are UP
./scripts/edutrack.sh status
```

| Role | Client | Synthetic Credentials | Demo Walkthrough |
| --- | --- | --- | --- |
| **School Manager** | EduTrack Web (`http://localhost:5173`) | `manager@edutrack.local` / `Manager123!` | Inspect Dashboard + read-only Supervision overview, manage Classrooms/Subjects/Periods/Teachers/Enrollments, review `/analytics` |
| **Teacher** | EduTrack Web (`:5173`) & Boletim+ (`http://localhost:8088`) | `teacher@edutrack.local` / `Teacher123!` | Open *Minhas Turmas*, take daily Attendance (`UNRECORDED` default), record Lesson Journal (synced date), enter batch Grades (`Idempotency-Key` / `excused`), preview & export accessible CSV/HTML diary report |
| **Guardian** | Boletim+ (`http://localhost:8088`) & Web | `guardian@edutrack.local` / `Guardian123!` | Switch between linked dependents (Lucas & Sofia), inspect published report cards and average breakdown (confirming `DRAFT` grades stay hidden) |
| **Student** | Boletim+ (`http://localhost:8088`) & Web | `student@edutrack.local` / `Student123!` | Inspect own published subjects, activity scores, and average calculation transparency |

```bash
# 4. Stop local services cleanly when done (preserves Docker volumes)
./scripts/edutrack.sh stop
```
