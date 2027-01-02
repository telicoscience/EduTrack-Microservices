# Mensageria Assíncrona e Notificações — EduTrack Microservices (Sprint 11)

Este documento descreve a arquitetura orientada a eventos com **RabbitMQ**, os contratos de eventos de domínio, a estratégia de idempotência, retry e **Dead-Letter Queue (DLQ)**, e as regras de autorização do `notification-service` (`:8086`, banco `notification_db` `:5438`).

---

## 1. Topologia RabbitMQ

```mermaid
flowchart LR
    SS["student-service (:8081)"] -- "student.created" --> EX["TopicExchange<br/>edutrack.events (durable)"]
    AS["activity-service (:8083)"] -- "activity.created" --> EX
    GS["grade-service (:8084)"] -- "grade.created<br/>grade.published" --> EX

    EX -- "Bindings:<br/>student.created<br/>activity.created<br/>grade.created<br/>grade.published" --> Q["Queue (durable)<br/>edutrack.notifications.queue"]

    Q --> NS["notification-service (:8086)<br/>@RabbitListener + Idempotency"]
    NS --> DB[("PostgreSQL<br/>notification_db (:5438)")]

    Q -. "After 3 retries<br/>(default-requeue-rejected=false)" .-> DLX["DirectExchange<br/>edutrack.dlx (durable)"]
    DLX -- "edutrack.notifications.dlq" --> DLQ["Queue (durable)<br/>edutrack.notifications.dlq"]
```

### Componentes declarados

| Recurso AMQP | Tipo | Durável | Responsabilidade |
| --- | --- | --- | --- |
| `edutrack.events` | `TopicExchange` | Sim | Barramento central de eventos de domínio publicados pelos microsserviços |
| `edutrack.notifications.queue` | `Queue` | Sim | Fila principal consumida pelo `notification-service` com argumentos `x-dead-letter-exchange=edutrack.dlx` e `x-dead-letter-routing-key=edutrack.notifications.dlq` |
| `edutrack.dlx` | `DirectExchange` | Sim | Dead-Letter Exchange para mensagens rejeitadas após esgotamento de retries |
| `edutrack.notifications.dlq` | `Queue` | Sim | Dead-Letter Queue para inspeção operacional e reprocessamento seguro de mensagens com falha |

---

## 2. Contratos de Eventos

Todos os eventos seguem um envelope JSON padronizado com `eventId` (UUID v4), `eventType` (igual à routing key) e `occurredAt` (UTC ISO-8601). **Dados pessoais sensíveis como `cpf` nunca são publicados no broker** (minimização de dados / LGPD).

### 2.1 `student.created` (`student-service`)
- **Quando é publicado**: após persistir um novo estudante em `StudentService.create(...)`.
- **Campos**: `eventId`, `eventType`, `occurredAt`, `studentId`, `studentName`, `registration`, `grade`, `classGroup`.
- **Audiência no `notification-service`**: `STAFF_ONLY`.

### 2.2 `activity.created` (`activity-service`)
- **Quando é publicado**: após persistir uma nova atividade em `ActivityService.create(...)`.
- **Campos**: `eventId`, `eventType`, `occurredAt`, `activityId`, `title`, `type`, `status`, `classroomId`, `subjectId`, `academicPeriodId`, `maxScore`, `dueDate`.
- **Audiência no `notification-service`**: `STAFF_ONLY`.

### 2.3 `grade.created` (`grade-service`)
- **Quando é publicado**: após registrar qualquer nova nota em `GradeService.record(...)` (independentemente de `DRAFT` ou `PUBLISHED`).
- **Campos**: `eventId`, `eventType`, `occurredAt`, `gradeId`, `studentId`, `activityId`, `activityTitle`, `classroomId`, `subjectId`, `academicPeriodId`, `score`, `maxScore`, `status`.
- **Audiência no `notification-service`**: `STAFF_ONLY` (evento interno de acompanhamento/auditoria; **nunca** visível para estudantes ou responsáveis).

### 2.4 `grade.published` (`grade-service`)
- **Regra de negócio crítica**: **notas em `DRAFT` nunca disparam `grade.published`**.
- **Quando é publicado**:
  1. Em `GradeService.record(...)`, somente quando a nota nasce com `status == PUBLISHED`; ou
  2. Em `GradeService.update(...)`, somente na transição `previousStatus != PUBLISHED && saved.getStatus() == PUBLISHED`.
- **Campos**: mesmo envelope `GradeEvent` com `eventType = "grade.published"` e `status = "PUBLISHED"`.
- **Audiência no `notification-service`**: `STUDENT_AND_GUARDIAN`.

---

## 3. Desacoplamento, Idempotência e Tratamento de Falhas

### 3.1 Desacoplamento entre produtores e consumidor
- Produtores publicam de forma **fail-safe**: caso o RabbitMQ esteja indisponível, o erro é registrado em log (`WARN`) sem derrubar a operação HTTP transacional do serviço de domínio.
- O consumidor configura `Jackson2JsonMessageConverter` com `Jackson2JavaTypeMapper.TypePrecedence.INFERRED`, ignorando o cabeçalho `__TypeId__` específico da classe Java do produtor e desserializando diretamente em `EduTrackEventMessage` com `@JsonIgnoreProperties(ignoreUnknown = true)`.

### 3.2 Idempotência (*at-least-once delivery*)
- A tabela `notifications` define uma restrição `UNIQUE` em `event_id` (`uk_notifications_event_id`).
- `NotificationEventProcessor` verifica `existsByEventId(eventId)` antes de persistir e trata `DataIntegrityViolationException` para entregas concorrentes duplicadas, evitando notificações repetidas.

### 3.3 Retry com backoff exponencial e DLQ
Configuração ativa em `notification-service/src/main/resources/application.properties`:
- `spring.rabbitmq.listener.simple.retry.enabled=true`
- `spring.rabbitmq.listener.simple.retry.max-attempts=3`
- `spring.rabbitmq.listener.simple.retry.initial-interval=1000ms`
- `spring.rabbitmq.listener.simple.retry.multiplier=2.0`
- `spring.rabbitmq.listener.simple.default-requeue-rejected=false`

Quando um evento é inválido (ex.: `eventId` vazio, `eventType` desconhecido ou `grade.published` com status diferente de `PUBLISHED`) ou ocorre falha persistente, o listener tenta 3 vezes (`1s → 2s → 4s`) e rejeita sem requeue, fazendo o RabbitMQ encaminhar a mensagem para **`edutrack.notifications.dlq`**.

---

## 4. Autorização nas Notificações (`notification-service`)

Todos os endpoints de `/notifications/**` exigem JWT HS256 válido emitido pelo `identity-service` (`401 Unauthorized` sem token) e aplicam regras em `NotificationAccessPolicy`:

| Papel (`role`) | Visibilidade em `GET /notifications` e `GET /notifications/{id}` | Ação `PATCH /notifications/{id}/read` |
| --- | --- | --- |
| `MANAGER` | Todas as notificações (`STAFF_ONLY` e `STUDENT_AND_GUARDIAN`) | Permitido para qualquer notificação |
| `TEACHER` | Apenas notificações cujo `(classroomId, subjectId, academicPeriodId)` corresponde a uma atribuição `ACTIVE` em `classroom-service` (`/teachers/me/assignments`) | Permitido apenas dentro do próprio escopo docente (`403` fora) |
| `STUDENT` | Apenas `STUDENT_AND_GUARDIAN` do próprio `studentId` resolvido em `student-service` (`/students/me`). Nunca vê `STAFF_ONLY` nem outro aluno (`403`) | Permitido apenas nas próprias notificações (`403` fora) |
| `GUARDIAN` | Apenas `STUDENT_AND_GUARDIAN` dos dependentes com vínculo `ACTIVE` em `student-service` (`/guardians/me/students`). Revogação bloqueia acesso imediatamente (`403`) | Permitido apenas nas notificações de dependentes ativos (`403` fora) |

---

## 5. Validação Local

1. Subir infraestrutura (PostgreSQL + RabbitMQ):
   ```bash
   docker compose up -d
   ```
2. Executar o `notification-service`:
   ```bash
   cd notification-service && ./mvnw spring-boot:run
   ```
3. Inspecionar a topologia em `http://localhost:15672` (Exchanges `edutrack.events` e `edutrack.dlx`; Queues `edutrack.notifications.queue` e `edutrack.notifications.dlq`).
4. Consultar Swagger UI em `http://localhost:8086/swagger-ui/index.html` ou consultar notificações via REST:
   ```bash
   curl -H "Authorization: Bearer $TOKEN" http://localhost:8086/notifications
   curl -H "Authorization: Bearer $TOKEN" http://localhost:8086/notifications/unread-count
   curl -X PATCH -H "Authorization: Bearer $TOKEN" http://localhost:8086/notifications/1/read
   ```

---

## 6. Transactional Outbox Pattern & Reliable Delivery (Sprint 28 / #89, ADR 0006)

To eliminate dual-write event loss between PostgreSQL and RabbitMQ (when the broker is temporarily unreachable or the JVM terminates right after DB commit), `grade-service` implements a **Polling Transactional Outbox** ([ADR 0006](adr/0006-transactional-outbox-pattern.md)):

- **Flyway schema (`grade-service/src/main/resources/db/migration/V2__outbox_events.sql`):** Table `outbox_events` inside `grade_db` (`event_id` unique, `aggregate_type`, `aggregate_id`, `routing_key`, `payload_json`, `status`, `attempts`, `next_attempt_at`, `last_error`, `created_at`, `published_at`).
- **Atomic write:** When `app.messaging.outbox.enabled=true` (default), `GradeEventPublisher` writes `OutboxEvent` rows inside the exact same PostgreSQL `@Transactional` boundary as `Grade` and `GradeHistory`. If the grade transaction rolls back, no phantom outbox row is persisted.
- **Relay & exponential backoff (`OutboxRelayWorker`):** Polls eligible `PENDING` rows (`next_attempt_at <= now`), publishes the exact `GradeEvent` JSON with original `eventId` to `edutrack.events`, marks `PUBLISHED` on broker confirmation, or retries with bounded exponential backoff (`min(300s, 2^attempts s)`) if RabbitMQ is unavailable. Published rows older than `app.messaging.outbox.retention-days` (default `7`) are pruned automatically.
- **Feature-flag rollback:** Set `app.messaging.outbox.enabled=false` to revert cleanly to direct publishing without dropping `outbox_events`.
- **End-to-end verification:** `GradeOutboxRelayTCIT` simulates a broker outage during DB commit, verifies the `PENDING` row persists atomically, restores delivery to real RabbitMQ 3, and confirms zero lost events; `NotificationPostgresAndRabbitMqTCIT` proves duplicate redelivery of the same `eventId` creates exactly one notification and poison messages route to `edutrack.notifications.dlq`.

---

## 7. Scoped Announcements, Delivery Preferences & External Channel Evaluation (Sprint 33 / #119)

### 7.1 Scoped Administrative Announcements (`POST /notifications/announcements`)
- Restricted strictly to **`MANAGER`** (`SecurityConfig` + `NotificationService`).
- Supports two audiences:
  - `SCHOOL_ALL`: school-wide institutional notices visible to active staff, students, and actively linked guardians.
  - `CLASSROOM_SCOPE`: requires `classroomId`; visible to managers, teachers with an `ACTIVE` teaching assignment in that classroom, and active students/guardians within scope.
- **Revoked-Guardian Exclusion (LGPD Art. 14):** `NotificationAccessPolicy` checks live active dependent links via `student-service` (`/guardians/me/students`). Any guardian whose relationships were revoked (`allowedStudentIds.isEmpty()`) sees **zero** announcements and receives `403 Forbidden` on direct `GET` or `PATCH /read`.
- **Read Receipts:** `PATCH /notifications/{id}/read` persists `read=true`, `readAt` (UTC instant), and `readByUserId` after verifying caller access.

### 7.2 User Delivery Preferences (`GET/PUT /notifications/preferences`)
- Persisted in PostgreSQL via Flyway `V2__announcements_and_preferences.sql` (`notification_preferences` table, keyed by `user_id`).
- Defaults follow **privacy by default (opt-in)**: `inAppEnabled=true`, `announcementsEnabled=true`, `gradeAlertsEnabled=true`, **`emailOptIn=false`**, **`pushOptIn=false`**, and `externalChannelsActive=false`.

### 7.3 Email & Push Channel Evaluation (No Paid Provisioning)

| Channel | Candidate Providers | Estimated Monthly Cost (500-student pilot) | LGPD & Consent Constraints | Current Decision |
| --- | --- | --- | --- | --- |
| **In-App Notifications** | `notification-service` + PostgreSQL + RabbitMQ | \$0 (included in core stack) | Scoped by RBAC + live guardian revocation | **Active (Primary)** |
| **Email** | AWS SES (~US\$ 0.10 / 1,000 emails) or Resend Free/Pro | US\$ 0–20/mo | Requires explicit guardian `emailOptIn=true`, signed DPA with provider, SPF/DKIM/DMARC, zero raw grades/CPF in email body (deep-link only) | **Deferred until pilot approval & DPA** (`externalChannelsActive=false`) |
| **Mobile Push** | Expo Push Service / FCM / APNs | US\$ 0 (free tier) | Requires explicit OS permission + `pushOptIn=true`, revocable device push tokens wiped on logout, generic lock-screen payload ("New school notice") | **Deferred until native mobile store release** (`externalChannelsActive=false`) |
