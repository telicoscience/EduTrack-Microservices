# Arquitetura - EduTrack Microservices

## Visão geral

Arquitetura de microsserviços orientada a domínio, com persistência separada por serviço e integração síncrona (HTTP) + assíncrona (RabbitMQ).

## Serviços e responsabilidades

- **identity-service**: autenticação de usuários (`UserAccount`), hashes BCrypt, papéis (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN`) e emissão de JWT HS256 stateless (`identity_db`, porta `8085`).
- **student-service**: CRUD de alunos, cadastro de responsáveis (`Guardian`) e vínculos N:M responsável-estudante (`GuardianStudentRelationship`), com autorização por papel/vínculo e minimização de dados pessoais (LGPD — ocultação/mascaramento de `cpf`).
- **classroom-service**: CRUD de turmas (`Classroom`), disciplinas (`Subject`), períodos letivos (`AcademicPeriod`), cadastro acadêmico de professores (`Teacher`), atribuições docentes (`TeachingAssignment` + `/teachers/me/assignments`) e matrículas (`Enrollment`) com histórico acadêmico e controle de acesso por papel.
- **activity-service**: cadastro de atividades e avaliações (`Activity`), tipos (`EXAM`, `ASSIGNMENT`, `PROJECT`, `QUIZ`, `PARTICIPATION`, `RECOVERY`), ciclo de vida (`DRAFT`, `PUBLISHED`, `CLOSED`, `CANCELLED`), pontuação máxima e peso (`BigDecimal`), validando referências e escopo de atribuição docente via REST contra `classroom-service` (`activity_db`, porta `8083`).
- **grade-service**: lançamento de notas (`Grade`), histórico auditável com identidade do ator (`GradeHistory`: `actorUserId`, `actorEmail`, `actorRole`), políticas configuráveis e versionadas (`GradingPolicy`), cálculo de médias/recuperação e boletins (`/report-cards/student/{studentId}`), validando estudante/vínculo de responsável no `student-service`, atividade no `activity-service` e escopo docente no `classroom-service` (`grade_db`, porta `8084`).
- **notification-service**: consumo de eventos (`student.created`, `activity.created`, `grade.created`) e logging (planejado — Sprint 11).
- **api-gateway**: porta de entrada única (`/api/*`) para os clientes (planejado — Sprint 12).

Consulte o modelo detalhado do domínio acadêmico, diagramas ER e ADRs em [academic-domain.md](academic-domain.md) e a arquitetura de identidade, RBAC e auditoria em [identity-and-access.md](identity-and-access.md).

## Comunicação

- **HTTP (REST) com propagação de JWT (`Authorization: Bearer <token>`)**
  - `identity-service` autentica credenciais (`POST /auth/login`) e emite tokens HS256 validados localmente nos demais microsserviços.
  - `classroom-service` valida aluno, perfil próprio (`STUDENT`) e dependentes ativos (`GUARDIAN`) consultando `student-service`.
  - `activity-service` valida turma, disciplina ativa, período aberto/datas e atribuições ativas do professor (`/teachers/me/assignments`) consultando `classroom-service`.
  - `grade-service` valida aluno/dependentes no `student-service`, atividade no `activity-service` e atribuições do professor no `classroom-service`.
- **RabbitMQ**
  - student-service publica `student.created`.
  - activity-service publica `activity.created`.
  - grade-service publica `grade.created`.
  - notification-service consome todos os eventos.

## Persistência

Cada serviço de domínio possui seu próprio banco PostgreSQL:

- `student-db` (`:5433`)
- `classroom-db` (`:5434`)
- `activity-db` (`:5435`)
- `grade-db` (`:5436`)
- `identity-db` (`:5437`)

## Fases de entrega

1. Base + student-service
2. classroom-service
3. activity-service
4. grade-service
5. Mensageria
6. Gateway
7. Testes
8. DevOps/documentação final
