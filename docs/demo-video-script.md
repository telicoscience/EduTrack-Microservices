# EduTrack — 2–3 Minute English Technical Demonstration Script & Storyboard

> **Tracked Issue:** [#131 — Portfolio 02: Technical demonstration video (2–3 min English walkthrough)](https://github.com/telicoscience/EduTrack-Microservices/issues/131) | **Parent Epic:** [#57 — Developer Portfolio & Engineering Evidence](https://github.com/telicoscience/EduTrack-Microservices/issues/57)  
> **Target Duration:** **2 min 35 s (155 seconds)** — strictly inside the 120–180 second recruiter attention window.  
> **Data Safety Rule:** Record **exclusively** against a clean synthetic local or demo environment. Never display real student names, real CPFs, real emails, or `.env` secrets.

---

## 1. Pre-Recording Environment Reset (Deterministic Synthetic State)

Run these commands 5 minutes before recording to guarantee a clean, reproducible synthetic dataset and healthy services:

```bash
# 1. Start the full local stack (6 PostgreSQL DBs, RabbitMQ, 7 Spring Boot services, Web :5173, Mobile Web :8088)
./scripts/edutrack.sh start --seed

# 2. Optional: seed the richer 104-student synthetic pilot school or 3-school network dataset
python3 scripts/seed-demo-data.py --profile pilot

# 3. Start the local Grafana / Prometheus observability stack (Grafana at http://localhost:3000)
docker compose -f docker-compose.observability.yml up -d

# 4. Verify every service is healthy before pressing Record
./scripts/edutrack.sh status
```

If re-recording a second take after mutating grades or attendance, reset cleanly via [`scripts/reset-demo-environment.sh`](../scripts/reset-demo-environment.sh) or re-run the idempotent seeder.

### Pre-Flight Recording Checklist (1080p, 16:9)
- [ ] Open 4 clean browser tabs in order:
  1. `http://localhost:5173/login` (**EduTrack Web** — 1440×900 desktop window)
  2. `http://localhost:8088` (**Boletim+ Mobile** — 390×844 mobile viewport in DevTools or side-by-side window)
  3. `http://localhost:15672` (**RabbitMQ Management** — `edutrack.events` & `edutrack.notifications.queue`, no password shown on screen)
  4. `http://localhost:3000` (**Grafana** — Dashboard `01 - Platform Overview` / `07 - Academic Workflow Performance`)
- [ ] Hide browser bookmarks bar, desktop notifications, and terminal `.env` files.
- [ ] Confirm synthetic demo accounts work (`manager@edutrack.local`, `teacher@edutrack.local`, `guardian@edutrack.local`, `student@edutrack.local` — local dev synthetic fixtures only).
- [ ] Test microphone clarity and pace (~130–145 words/minute; ~360 spoken words total).

---

## 2. Timed Storyboard & English Voiceover Script (155 Seconds Total)

| Timecode | Duration | Visual / Screen Action | Spoken English Narration (~360 words) |
| --- | :---: | --- | --- |
| **0:00 – 0:20** | 20 s | Title card (`EduTrack — Less paperwork. More teaching.`) → transition to [`docs/diagrams/architecture.png`](diagrams/architecture.png) highlighting the 7 Spring Boot services, 6 PostgreSQL 16 DBs, and RabbitMQ behind API Gateway `:8080`. | *"Hi, I'm the creator of EduTrack — an educational management platform built around one goal: less paperwork, more teaching. Under the hood, EduTrack runs seven Java 21 Spring Boot microservices, six isolated PostgreSQL databases managed with Flyway, RabbitMQ for asynchronous events, React 19 on the web, and React Native with Expo on mobile."* |
| **0:20 – 0:45** | 25 s | Tab 1 (`EduTrack Web /login`): Sign in as `TEACHER` (`teacher@edutrack.local`). Briefly show DevTools Network tab returning `403 Forbidden` if an unauthorized manager endpoint is requested, proving server-side JWT + RBAC enforcement. | *"Security and privacy come first because schools handle minors' data. Authentication uses stateless HS256 JWTs with rotating refresh sessions and lockout protection in `identity-service`. Every microservice enforces role and resource ownership server-side — so a teacher only sees assigned classes, and unauthorized administrative calls fail closed with HTTP 403, never relying on hidden frontend buttons."* |
| **0:45 – 1:25** | 40 s | Teacher clicks **My Classes** → opens assigned classroom workspace → switches cleanly between **Attendance** (marks present/absent in one click) and **4-Term Spreadsheet Gradebook** (enters a grade via keyboard, saves with `Idempotency-Key`, shows `DRAFT` vs `PUBLISHED` and audit history + A4 printable report preview). | *"Here is the core teacher workflow on EduTrack Web. From My Classes, a teacher enters daily attendance and moves straight into the keyboard-driven four-term gradebook. Grades are computed with `BigDecimal` precision, protected by JPA optimistic locking and client `Idempotency-Key` headers, and saved in partial-success batches returning HTTP 207 Multi-Status. Every edit writes an actor-attributed audit record, and the workspace isolates partial service outages with `Promise.allSettled` so one degraded module never blocks attendance."* |
| **1:25 – 1:55** | 30 s | Tab 2 (`Boletim+ Mobile` at 390×844): Sign in as `GUARDIAN` (`guardian@edutrack.local`). Switch between two linked synthetic dependents (showing synchronous state reset), open a read-only published report card (draft grades hidden), and open **Family Communications** showing the live absence/grade alert feed. | *"For families and quick classroom work, Boletim+ Mobile shares the exact same backend contracts with offline-first sync queues. Signed in as a guardian, switching dependents clears previous student state synchronously so two children's records never bleed together. Guardians see only published grades — never teacher drafts — and revoking a guardian link in `student-service` immediately blocks access across every service."* |
| **1:55 – 2:20** | 25 s | Tab 3 (`RabbitMQ :15672`): Show `edutrack.events` Topic Exchange routing `grade.published` and `attendance.absent` to `edutrack.notifications.queue` + `edutrack.notifications.dlq`. Briefly flash `OutboxRelayWorker.java` or `V2__outbox_events.sql` for 3 seconds. | *"To prevent lost family alerts when the broker restarts, `grade-service` uses a Polling Transactional Outbox in the same PostgreSQL transaction as the grade itself. RabbitMQ routes events to `notification-service`, which deduplicates by `eventId`, retries with exponential backoff, and isolates poison messages into a dead-letter queue."* |
| **2:20 – 2:35** | 15 s | Tab 4 (`Grafana :3000`): Show `01 - Platform Overview` / `07 - Academic Workflow Performance` dashboards (zero-PII custom metrics, latency, HikariCP) → end card with GitHub Actions **17/17 green** badge, k6 `102 ms` p95 baseline, Terraform IaC (`≤ $35/mo`), and repo URL. | *"Finally, the whole stack is production-minded: seven Grafana dashboards, Prometheus alerts, encrypted six-database backups verified in a six-second disposable restore drill, a 17-job CI pipeline with real PostgreSQL and RabbitMQ Testcontainers, and k6 load tests hitting 102 milliseconds p95. Thanks for watching — check the repository for the architecture case study and SRE evidence pack."* |

---

## 3. Post-Recording Publication Checklist (Owner Action)

Once recorded and verified by the repository owner:
- [ ] Confirm final runtime is between **2:00 and 3:00** (120–180 seconds).
- [ ] Visually audit every frame to verify **zero** secrets, tokens, or real personal data appeared.
- [ ] Add English subtitles/captions (`.srt` / YouTube CC) for accessibility.
- [ ] Add the hosted video link (YouTube unlisted/public or GitHub README preview) to [`README.md`](../README.md) and [`docs/portfolio-roadmap.md`](portfolio-roadmap.md), and close Issue [#131](https://github.com/telicoscience/EduTrack-Microservices/issues/131).
