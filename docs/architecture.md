# Arquitetura - EduTrack Microservices

## Visão geral

Arquitetura de microsserviços orientada a domínio, com persistência separada por serviço e integração síncrona (HTTP) + assíncrona (RabbitMQ).

## Serviços e responsabilidades

- **student-service**: CRUD de alunos, cadastro de responsáveis (`Guardian`) e vínculos N:M responsável-estudante (`GuardianStudentRelationship`), preservando a fronteira de privacidade de menores.
- **classroom-service**: CRUD de turmas (`Classroom`), disciplinas (`Subject`), períodos letivos (`AcademicPeriod`), cadastro acadêmico de professores (`Teacher`), atribuições docentes (`TeachingAssignment`) e matrículas (`Enrollment`) com histórico acadêmico.
- **activity-service**: cadastro de atividades e avaliações (`Activity`), tipos (`EXAM`, `ASSIGNMENT`, `PROJECT`, `QUIZ`, `PARTICIPATION`, `RECOVERY`), ciclo de vida (`DRAFT`, `PUBLISHED`, `CLOSED`, `CANCELLED`), pontuação máxima e peso (`BigDecimal`), validando `classroomId`, `subjectId`, `academicPeriodId` e `teachingAssignmentId` via REST contra `classroom-service` (`activity_db`, porta `8083`).
- **grade-service**: lançamento de notas (`Grade`), histórico auditável (`GradeHistory`), políticas configuráveis e versionadas (`GradingPolicy`), cálculo de médias/recuperação e boletins (`/report-cards/student/{studentId}`), validando estudante no `student-service` e atividade no `activity-service` (`grade_db`, porta `8084`).
- **notification-service**: consumo de eventos (`student.created`, `activity.created`, `grade.created`) e logging (planejado — Sprint 11).
- **api-gateway**: porta de entrada única (`/api/*`) para os clientes (planejado — Sprint 12).

Consulte o modelo detalhado do domínio acadêmico, diagramas ER e ADRs em [academic-domain.md](academic-domain.md).

## Comunicação

- **HTTP (REST)**
  - `classroom-service` valida aluno consultando `student-service`.
  - `activity-service` valida turma, disciplina ativa, período aberto/datas e atribuição docente consultando `classroom-service`.
  - `grade-service` valida aluno e atividade consultando `student-service` e `activity-service`.
- **RabbitMQ**
  - student-service publica `student.created`.
  - activity-service publica `activity.created`.
  - grade-service publica `grade.created`.
  - notification-service consome todos os eventos.

## Persistência

Cada serviço de domínio possui seu próprio banco PostgreSQL:

- `student-db`
- `classroom-db`
- `activity-db`
- `grade-db`

## Fases de entrega

1. Base + student-service
2. classroom-service
3. activity-service
4. grade-service
5. Mensageria
6. Gateway
7. Testes
8. DevOps/documentação final
