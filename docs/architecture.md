# Arquitetura - EduTrack Microservices

A [ADR 0001](adr/0001-web-mobile-strategy.md) define como o EduTrack Web e o Boletim+ compartilham registros acadêmicos, permissões e controle de versões. A [matriz de responsabilidades](platform-capabilities.md) separa as funcionalidades atuais das planejadas.

## Visão geral

Arquitetura de microsserviços orientada a domínio, com persistência separada por serviço e integração síncrona (HTTP) + assíncrona (RabbitMQ).

## Serviços e responsabilidades

- **identity-service**: autenticação de usuários (`UserAccount`), hashes BCrypt, papéis (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN`) e emissão de JWT HS256 stateless (`identity_db`, porta `8085`).
- **student-service**: CRUD de alunos, cadastro de responsáveis (`Guardian`) e vínculos N:M responsável-estudante (`GuardianStudentRelationship`), com autorização por papel/vínculo e minimização de dados pessoais (LGPD — ocultação/mascaramento de `cpf`).
- **classroom-service**: CRUD de turmas (`Classroom`), disciplinas (`Subject`), períodos letivos (`AcademicPeriod`), cadastro acadêmico de professores (`Teacher`), atribuições docentes (`TeachingAssignment` + `/teachers/me/assignments`) e matrículas (`Enrollment`) com histórico acadêmico e controle de acesso por papel.
- **activity-service**: cadastro de atividades e avaliações (`Activity`), tipos (`EXAM`, `ASSIGNMENT`, `PROJECT`, `QUIZ`, `PARTICIPATION`, `RECOVERY`), ciclo de vida (`DRAFT`, `PUBLISHED`, `CLOSED`, `CANCELLED`), pontuação máxima e peso (`BigDecimal`), validando referências e escopo de atribuição docente via REST contra `classroom-service` (`activity_db`, porta `8083`).
- **grade-service**: lançamento de notas (`Grade`), histórico auditável com identidade do ator (`GradeHistory`: `actorUserId`, `actorEmail`, `actorRole`), políticas configuráveis e versionadas (`GradingPolicy`), cálculo de médias/recuperação, boletins (`/report-cards/student/{studentId}`) e **Learning Analytics** (`/analytics/overview`, `/analytics/data-quality`, `/analytics/students/{studentId}/trends` — indicadores descritivos, tendências e checagens de qualidade de dados), validando estudante/vínculo de responsável no `student-service`, atividade no `activity-service` e escopo docente no `classroom-service` (`grade_db`, porta `8084`).
- **notification-service**: consumo assíncrono via RabbitMQ (`edutrack.events` → `edutrack.notifications.queue`, com idempotência por `eventId`, 3 tentativas com backoff e Dead-Letter Queue `edutrack.dlx` → `edutrack.notifications.dlq`), simulação estruturada de entrega e API REST autorizada (`/notifications`, `/notifications/unread-count`, `/notifications/{id}/read`) validando escopo de aluno, responsável ativo e professor (`notification_db`, porta `8086`).
- **api-gateway**: porta de entrada única (`/api/*`, porta `8080`, Spring Cloud Gateway Server WebMVC) com roteamento para os 6 microsserviços de domínio, propagação transparente de JWT, CORS centralizado, `X-Correlation-Id`, cabeçalhos de segurança/HSTS prontos para HTTPS e tratamento estruturado de `503`.

Consulte o modelo detalhado do domínio acadêmico, diagramas ER e ADRs em [academic-domain.md](academic-domain.md), o estudo de caso comparativo de microsserviços vs. monólito modular e trade-offs reais em [architecture-case-study.md](architecture-case-study.md), a arquitetura de identidade, RBAC e auditoria em [identity-and-access.md](identity-and-access.md), a topologia de mensageria/notificações em [messaging-and-notifications.md](messaging-and-notifications.md) e o gateway/dockerização/CI em [api-gateway-and-devops.md](api-gateway-and-devops.md).

## Comunicação

- **HTTP (REST) com propagação de JWT (`Authorization: Bearer <token>`)**
  - `identity-service` autentica credenciais (`POST /auth/login`) e emite tokens HS256 validados localmente nos demais microsserviços.
  - `classroom-service` valida aluno, perfil próprio (`STUDENT`) e dependentes ativos (`GUARDIAN`) consultando `student-service`.
  - `activity-service` valida turma, disciplina ativa, período aberto/datas e atribuições ativas do professor (`/teachers/me/assignments`) consultando `classroom-service`.
  - `grade-service` valida aluno/dependentes no `student-service`, atividade no `activity-service` e atribuições do professor no `classroom-service`.
- **RabbitMQ (`edutrack.events` TopicExchange + `edutrack.dlx` / `edutrack.notifications.dlq`)**
  - `student-service` publica `student.created` (sem `cpf`).
  - `activity-service` publica `activity.created`.
  - `grade-service` publica `grade.created` (interno/staff) e `grade.published` (somente notas `PUBLISHED` ou transição `DRAFT → PUBLISHED`).
  - `notification-service` consome os 4 eventos de forma idempotente (`event_id` único), com retry exponencial (3 tentativas) e encaminhamento de falhas para `edutrack.notifications.dlq`.

## Persistência

Cada serviço de domínio possui seu próprio banco PostgreSQL:

- `student-db` (`:5433`)
- `classroom-db` (`:5434`)
- `activity-db` (`:5435`)
- `grade-db` (`:5436`)
- `identity-db` (`:5437`)
- `notification-db` (`:5438`)

## Fases de entrega

1. Base + student-service
2. classroom-service
3. activity-service
4. grade-service
5. Mensageria
6. Gateway
7. Testes
8. DevOps/documentação final
