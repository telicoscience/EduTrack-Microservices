# 2026-05-29

## Problema
Erro de persistência ao salvar Student.

## Sintoma
HTTP 500 durante POST /students.

## Causa
Tabela criada sem auto incremento na coluna id.

## Solução
Recriação da tabela pelo Hibernate.

## Aprendizado
Diferença entre mapeamento JPA e schema físico do banco.

## PUT Student Endpoint

# 30-05-2026

### Problema

Aplicação não iniciava após implementação do endpoint PUT.

### Investigação

Após corrigir problemas de conexão com PostgreSQL, o Spring continuava falhando durante o startup.

### Causa

Erro de sintaxe na anotação:

@PutMapping("/{id")

faltando a chave de fechamento.

### Solução

Corrigido para:

@PutMapping("/{id}")

### Aprendizado

Aprendi a interpretar mensagens de erro do Spring MVC relacionadas ao mapeamento de rotas.

## Student Update Endpoint

### Objetivo
Implementar atualização de alunos com persistência real.

### Implementação
- Criado endpoint `PUT /students/{id}`
- Reutilizado `CreateStudentRequest` como DTO de entrada
- Atualização feita no `StudentService`
- Persistência feita via `StudentRepository.save()`

### Problemas encontrados
- Erro de rota por falta de `}` em `@PutMapping("/{id}")`
- Erro de digitação em `@RequestBody`
- Erro recorrente de conexão quando o PostgreSQL não estava rodando

### Aprendizados
- `PUT` representa atualização de recurso em APIs REST
- `save()` no JPA pode inserir ou atualizar
- Logs do Spring indicam problemas de rota, injeção, banco e validação

---

# 2026-12-16 — Validação e encerramento da Sprint 5

## Problema resolvido
Consolidar evidências automatizadas para todos os critérios de aceitação da Sprint 5 (issue #2), complementando os testes manuais realizados localmente pelo proprietário.

## Conceitos técnicos empregados
- Testes unitários de serviço com JUnit 5 e Mockito (`student-service` e `classroom-service`).
- Testes unitários da camada cliente HTTP do frontend com `node:test` e mock de `fetch`.
- Análise estática com ESLint e build de produção com Vite.
- Testes End-to-End (E2E) com Playwright controlando Chromium real contra APIs Spring Boot e bancos PostgreSQL descartáveis.
- Centralização de requisições HTTP (`frontend/src/api/client.js`) e configuração via variáveis de ambiente (`VITE_STUDENT_API_URL`, `VITE_CLASSROOM_API_URL`).

## Decisões arquiteturais
- Executar a suíte E2E contra containers PostgreSQL descartáveis (`--rm`, sem volumes persistentes) nas portas temporárias `15433` e `15434`, evitando poluir os bancos de desenvolvimento (`5433`/`5434`).
- Manter os dados de teste 100% sintéticos e efêmeros, validando o ciclo completo de criação, validação de campo obrigatório, busca, edição, recarregamento de página, cancelamento de exclusão, exclusão definitiva e tratamento de `404`.

## Alternativas consideradas
- Executar E2E diretamente nos bancos locais persistentes: descartado por risco de misturar dados sintéticos de teste com dados de desenvolvimento local e violar a política de bancos descartáveis.

## Dificuldades encontradas
- As portas padrão (`8081`, `8082`, `5173`) estavam ocupadas pelos processos locais de validação manual; foram encerrados temporariamente com autorização do proprietário para execução limpa da suíte Playwright e os containers descartáveis foram removidos ao final.

## Testes executados e resultados
- `student-service` (`./mvnw test`): **7/7 aprovados** (`StudentServiceTest`).
- `classroom-service` (`./mvnw test`): **6/6 aprovados** (`ClassroomServiceTest`).
- `frontend` (`npm run lint`): **aprovado sem erros**.
- `frontend` (`npm test`): **5/5 aprovados** (`tests/api.test.js`).
- `frontend` (`npm run build`): **build concluído sem erros**.
- `frontend` (`npm run test:e2e` com Playwright + PostgreSQL descartáveis): **2/2 cenários aprovados** (`Student` e `Classroom` — criar, validar nome vazio, editar, recarregar, cancelar exclusão, excluir e validar `404`).

## Conhecimentos relevantes para entrevistas técnicas
- Diferença entre testes unitários (isolam uma unidade com mocks), testes de integração (validam fronteiras entre componentes/banco) e testes E2E (simulam a jornada real do usuário ponta a ponta no navegador).
- Importância de bancos descartáveis e dados sintéticos em pipelines de teste para garantir idempotência, isolamento e privacidade.

---

# 2026-12-16 — Sprint 6 / Task 6.1 — Modelagem do domínio acadêmico e fronteiras de serviços

## Problema resolvido
Definir o modelo de domínio acadêmico completo (`Student`, `Classroom`, `Subject`, `Teacher`, `AcademicPeriod`, `Enrollment`, `TeachingAssignment`, `Guardian` e `GuardianStudentRelationship`), garantindo isolamento de persistência por microsserviço (sem JPA cross-database) e compatibilidade com as Sprints 7–14 e com o roadmap de IHC docente (Sprints 15–23).

## Conceitos técnicos empregados
- Domain-Driven Design (DDD): Bounded Contexts, Aggregate Roots e fronteiras explícitas de propriedade de dados.
- Database-per-Service e referências por ID entre microsserviços (`Enrollment.studentId`) validadas via contrato REST.
- Modelagem explícita de relacionamentos N:M com atributos próprios e ciclo de vida (`GuardianStudentRelationship`, `TeachingAssignment`, `Enrollment`).
- Architectural Decision Records (ADRs) e diagramas editáveis em Mermaid (`erDiagram`, `flowchart`, `stateDiagram-v2`).

## Decisões arquiteturais
- **ADR-001**: `Subject`, `AcademicPeriod`, `Teacher`, `TeachingAssignment` e `Enrollment` pertencem ao `classroom-service` (`classroom_db`); `Guardian` e `GuardianStudentRelationship` pertencem ao `student-service` (`student_db`).
- **ADR-002**: `Enrollment` referencia `studentId` como `Long` sem chave estrangeira JPA entre bancos, validado via REST contra `student-service` com tratamento explícito de `404` e `503`.
- **ADR-003**: Campos legados de `Student` (`grade`, `classGroup`, `shift`, `guardianName`, `averageScore`, `attendanceRate`) são mantidos intactos nesta sprint com estratégia documentada de migração gradual.
- **ADR-004**: `Teacher` e `Guardian` representam perfis acadêmicos/familiares com campo opcional `identityUserId` para a Sprint 9, sem autenticação improvisada.
- **ADR-005**: `TeachingAssignment` possui identificador próprio (`id`) e `Classroom`/`AcademicPeriod` suportam `schoolCode` opcional para viabilizar identificação inequívoca de contexto e múltiplos calendários nas Sprints 15–23.

## Alternativas consideradas
- Criar microsserviços dedicados para `teacher-service` e `guardian-service` agora: descartado para evitar complexidade operacional prematura enquanto o domínio acadêmico está sendo consolidado.
- Remover imediatamente campos acadêmicos legados de `Student`: descartado para evitar quebra do CRUD da Sprint 5 e do frontend atual sem estratégia de migração.

## Dificuldades encontradas
- Equilibrar a simplicidade da arquitetura atual (dois serviços Spring Boot ativos) com os requisitos futuros de IHC (múltiplas escolas, troca rápida de turmas e contexto docente explícito).

## Testes executados e resultados
- Tarefa exclusivamente de documentação e modelagem; revisão manual dos diagramas Mermaid e consistência com `docs/architecture.md`, `docs/product-discovery.md` e `docs/teacher-ux-roadmap.md`.

## Conhecimentos relevantes para entrevistas técnicas
- Por que microsserviços não devem compartilhar tabelas ou usar `@ManyToOne` entre bancos distintos (acoplamento de schema, deploys travados e perda de autonomia).
- Como evoluir um modelo de dados sem quebrar clientes existentes usando o padrão de convivência temporária (*expand and contract*).

---

# 2026-12-16 — Sprint 6 / Task 6.2 — Disciplinas (`Subject`) e Períodos Letivos (`AcademicPeriod`)

## Problema resolvido
Implementar o gerenciamento completo de disciplinas e períodos letivos no `classroom-service`, com persistência JPA, contratos REST com DTOs, validação de datas/unicidade, ciclo de vida de períodos e tratamento centralizado de exceções (`400`, `404`, `409`).

## Conceitos técnicos empregados
- Spring Data JPA, enums persistidos com `@Enumerated(EnumType.STRING)` e índices de unicidade em banco.
- Java 21 `record` para DTOs de resposta imutáveis (`SubjectResponse`, `AcademicPeriodResponse`).
- Bean Validation (`@NotBlank`, `@NotNull`, `@Positive`, `@Min`, `@Max`, `@Size`) combinada com validações de regras de negócio no serviço.
- `@RestControllerAdvice` padronizado no `classroom-service` cobrindo validação (`400`), regra de negócio (`400`), recurso ausente (`404`) e duplicidade (`409`).
- Documentação OpenAPI com anotações `@Tag` e `@Operation`.
- Testes unitários com JUnit 5/Mockito e testes de integração `@SpringBootTest` + `MockMvc` + H2 em modo PostgreSQL.

## Decisões arquiteturais
- Normalizar códigos de disciplina e período letivo (`trim` + uppercase) para impedir duplicidades causadas apenas por capitalização diferente.
- Desativação lógica de `Subject` (`active = false`) em `DELETE /subjects/{id}` para preservar integridade do histórico acadêmico.
- Bloquear alteração ou reabertura de `AcademicPeriod` com status `CLOSED`, preparando imutabilidade de diários encerrados (Sprint 22).
- Adicionar atributo opcional `schoolCode` em `Classroom` e `AcademicPeriod` sem quebrar contratos existentes de CRUD.

## Alternativas consideradas
- Exclusão física de disciplinas: descartada para não quebrar atribuições docentes e histórico de períodos encerrados.

## Dificuldades encontradas
- `GlobalExceptionHandler` do `classroom-service` ainda não tratava erros de validação Bean Validation (`MethodArgumentNotValidException`), o que foi corrigido mantendo compatibilidade com o formato JSON já usado pelo frontend e pelo `student-service`.

## Testes executados e resultados
- `classroom-service` (`./mvnw test`): **21/21 aprovados** (`ClassroomServiceTest` 6, `SubjectServiceTest` 6, `AcademicPeriodServiceTest` 6, `SubjectAndAcademicPeriodIntegrationTest` 3).

## Conhecimentos relevantes para entrevistas técnicas
- Por que `@Enumerated(EnumType.STRING)` é preferível a `EnumType.ORDINAL` (evita corrupção silenciosa ao reordenar ou inserir valores no enum).
- Separação entre validação sintática (Bean Validation na borda HTTP) e invariantes de domínio (regras de intervalo de datas, unicidade e transições de estado na camada de serviço).

---

# 2026-12-16 — Sprint 6 / Task 6.3 — Professores (`Teacher`) e Atribuições Docentes (`TeachingAssignment`)

## Problema resolvido
Implementar o cadastro acadêmico de professores e seus vínculos com turmas, disciplinas e períodos letivos (`TeachingAssignment`), mantendo separação explícita em relação às futuras contas de autenticação (Sprint 9) e fornecendo o contexto completo exigido pelo roadmap de IHC (Sprints 15–23).

## Conceitos técnicos empregados
- Relacionamentos JPA locais (`@ManyToOne(fetch = FetchType.LAZY)`) dentro de `classroom_db` e consultas JPQL com `JOIN FETCH` para evitar problema N+1.
- Normalização de `employeeCode` (uppercase) e `email` (lowercase) com checagem de unicidade (`409 Conflict`).
- Validação de consistência entre entidades (`teacher.active`, `subject.active`, `academicPeriod.status != CLOSED`, datas dentro do intervalo do período letivo).
- DTO de resposta enriquecido (`TeachingAssignmentResponse`) expondo `id` da atribuição + contexto legível (escola, ano, turma, turno, disciplina, período e docente).

## Decisões arquiteturais
- `Teacher` inclui apenas um campo opcional `identityUserId` como referência futura para a Sprint 9, sem senhas, tokens ou autenticação improvisada.
- Permitir que o mesmo professor atue em múltiplas disciplinas na mesma turma ou em múltiplas turmas, bloqueando apenas duplicidade ativa da tupla `(teacherId, classroomId, subjectId, academicPeriodId)`.
- Desativação lógica (`INACTIVE`) em vez de exclusão física para preservar histórico de atribuições.

## Alternativas consideradas
- Modelar a atribuição como `@ManyToMany` simples entre `Teacher`, `Classroom` e `Subject`: descartado porque não permite vincular ao `AcademicPeriod`, armazenar carga horária/datas/status nem gerar um `teachingAssignmentId` único para lançamentos docentes futuros.

## Dificuldades encontradas
- Limpeza entre testes de integração com chaves estrangeiras no H2 exigiu ordenar `deleteAll()` das tabelas filhas (`teaching_assignments`) antes das tabelas pai (`subjects`, `academic_periods`).

## Testes executados e resultados
- `classroom-service` (`./mvnw test`): **33/33 aprovados** (`TeacherServiceTest` 4, `TeachingAssignmentServiceTest` 7, `TeacherAndAssignmentIntegrationTest` 1, além das 21 suítes anteriores sem regressão).

## Conhecimentos relevantes para entrevistas técnicas
- Problema N+1 em Hibernate/JPA e como `JOIN FETCH` resolve carregamento de grafos em listagens filtradas.
- Por que entidades associativas ricas (`TeachingAssignment`) substituem `@ManyToMany` sempre que a relação possui ciclo de vida ou atributos próprios.

---

# 2026-12-16 — Sprint 6 / Task 6.4 — Matrículas (`Enrollment`) e integração entre serviços

## Problema resolvido
Implementar o ciclo de vida completo de matrículas acadêmicas no `classroom-service`, validando a existência do estudante no `student-service` por contrato REST explícito (sem JPA cross-database), controlando capacidade, impedindo duplicidades ativas no mesmo período e preservando integralmente o histórico acadêmico.

## Conceitos técnicos empregados
- Comunicação síncrona entre microsserviços com Spring `RestClient`, timeouts explícitos (`connect-timeout-ms`, `read-timeout-ms`) e abstração por interface (`StudentServiceClient`).
- Tradução explícita de falhas de integração: `404` do `student-service` propagado como `ResourceNotFoundException` (`404`); indisponibilidade/timeout/`5xx` traduzido para `ExternalServiceUnavailableException` (`503 Service Unavailable`).
- Transações atômicas com `@Transactional` na operação de transferência (`POST /enrollments/{id}/transfer`), encerrando a matrícula anterior como `TRANSFERRED` e criando nova matrícula `ACTIVE` sem apagar histórico.
- Testes de cliente HTTP com `MockRestServiceServer` e testes de integração `@SpringBootTest` com `@MockitoBean`.

## Decisões arquiteturais
- `Enrollment.studentId` armazenado como `Long` simples (ID pertencente ao `student-service`), preservando autonomia de bancos de dados.
- Impedir mais de uma matrícula `ACTIVE` do mesmo estudante no mesmo `AcademicPeriod` (`409 Conflict`), permitindo múltiplas matrículas em anos/períodos distintos e após transferência/cancelamento.
- Tornar status terminais (`TRANSFERRED`, `COMPLETED`, `CANCELLED`) imutáveis para preservar trilha de auditoria acadêmica.
- Manter intactos os campos acadêmicos legados em `Student` no `student-service`, seguindo o plano de migração gradual documentado na ADR-003.

## Alternativas consideradas
- Alterar `classroom_id` diretamente na matrícula existente ao transferir de turma: descartado porque sobrescreve o histórico de qual turma o estudante frequentou antes da transferência.
- Deixar de validar `studentId` no `student-service`: descartado porque permitiria matrículas órfãs apontando para estudantes inexistentes.

## Dificuldades encontradas
- Garantir isolamento de testes integrados do `StudentServiceClient` sem depender de rede externa nem acoplar os testes do `classroom-service` ao processo ativo do `student-service` — resolvido com `MockRestServiceServer` no teste do cliente e `@MockitoBean` no teste de integração do controller/serviço (além da validação real entre serviços na Task 6.6).

## Testes executados e resultados
- `classroom-service` (`./mvnw test`): **48/48 aprovados** (`RestStudentServiceClientTest` 4, `EnrollmentServiceTest` 8, `EnrollmentIntegrationTest` 3, mais 33 testes anteriores sem regressão).

## Conhecimentos relevantes para entrevistas técnicas
- Diferença entre `404 Not Found` (recurso inexistente no serviço dono), `409 Conflict` (violação de estado/unicidade/capacidade) e `503 Service Unavailable` (dependência externa indisponível).
- Preservação de histórico acadêmico via transições de estado imutáveis e transferências transacionais em vez de sobrescrita destrutiva.

---

# 2026-12-16 — Sprint 6 / Task 6.5 — Vínculos entre Responsáveis (`Guardian`) e Estudantes (`GuardianStudentRelationship`)

## Problema resolvido
Modelar e implementar vínculos N:M entre responsáveis e estudantes no `student-service` (`student_db`), com revogação auditável (sem exclusão destrutiva) e documentação explícita das regras futuras de acesso e privacidade de menores para a Sprint 9 (Identity & Access) e Sprint 10 (Boletim+).

## Conceitos técnicos empregados
- Entidade associativa explícita (`GuardianStudentRelationship`) com `GuardianRelationshipType`, `GuardianAccessScope`, `primaryGuardian`, `RelationshipStatus`, `startedAt`, `endedAt` e `revocationReason`.
- Consultas JPQL com `JOIN FETCH` e endpoints navegacionais (`/students/{id}/guardians` e `/guardians/{id}/students`).
- Separação explícita entre cadastro de domínio (`identityUserId` opcional) e autenticação/autorização real (Sprint 9).
- Testes unitários com JUnit 5/Mockito e testes de integração `@SpringBootTest` + `MockMvc` + H2.

## Decisões arquiteturais
- Alocar `Guardian` e `GuardianStudentRelationship` em `student-service` (`student_db`), preservando a fronteira de dados pessoais e privacidade de menores.
- Revogação lógica (`REVOKED` com data e motivo) em vez de exclusão física para manter trilha de auditoria exigida na proteção de dados de menores (LGPD Art. 14).
- Documentar explicitamente em `docs/guardian-access-policy.md` que **nenhum controle de autenticação/autorização está ativo nesta sprint**, evitando falsa sensação de segurança.

## Alternativas consideradas
- Usar apenas o campo textual `Student.guardianName`: descartado porque não suporta múltiplos responsáveis por estudante, múltiplos dependentes por responsável, escopo de acesso ou histórico de revogação.

## Dificuldades encontradas
- Garantir compatibilidade integral com os testes e payloads existentes de `Student` (`guardianName` mantido intacto como campo legado em transição).

## Testes executados e resultados
- `student-service` (`./mvnw test`): **17/17 aprovados** (`StudentServiceTest` 7, `GuardianServiceTest` 4, `GuardianRelationshipServiceTest` 4, `GuardianRelationshipIntegrationTest` 2).

## Conhecimentos relevantes para entrevistas técnicas
- Princípios de privacidade de menores (LGPD Art. 14): minimização de dados, revogação auditável e verificação server-side de vínculo antes de expor boletins.
- Por que nunca improvisar autenticação/autorização antes da camada dedicada de identidade (risco de bypass e falsa garantia de segurança).

---

# 2026-12-16 — Sprint 6 / Task 6.6 — Integração entre serviços, regressão e documentação final

## Problema resolvido
Validar de ponta a ponta a integração entre `student-service` e `classroom-service`, assegurar ausência de regressões nos CRUDs da Sprint 5 e no frontend React, verificar tratamento real de indisponibilidade (`503`) e atualizar README, contratos HTTP e OpenAPI.

## Conceitos técnicos empregados
- Testes de regressão de contrato REST e verificação automatizada de especificação OpenAPI (`/v3/api-docs`).
- Teste integrado real entre os dois serviços Spring Boot conectados a bancos PostgreSQL 16 descartáveis (`--rm`, sem volumes persistentes).
- Validação de resiliência de borda: derrubada controlada do `student-service` confirmando retorno `HTTP 503 Service Unavailable` no endpoint `POST /enrollments` do `classroom-service`.
- Regressão E2E com Playwright contra os backends atualizados da Sprint 6.

## Decisões arquiteturais
- Não expandir o frontend nesta sprint além da validação de regressão, preservando o escopo focado no domínio acadêmico backend e evitando acoplamento prematuro antes das Sprints 7–9.
- Documentar exemplos completos de requisições `curl` em `docs/endpoints.md` e referenciar os documentos de domínio e política de acesso diretamente no `README.md`.

## Alternativas consideradas
- Criar telas React para todos os novos recursos da Sprint 6 imediatamente: descartado por extrapolar o escopo da sprint e duplicar trabalho planejado para o workspace docente nas Sprints 15–23.

## Dificuldades encontradas
- Durante a Sprint 6 foi detectada uma renomeação externa da branch local para `main` antes do commit da Task 6.4; corrigido imediatamente sem perda de histórico via `git branch -m` e restauração da `main` apontando para `origin/main` (`41f6ca7`), preservando integralmente o `stash@{0}` original.

## Testes executados e resultados
- `student-service` (`./mvnw test`): **19/19 aprovados** (unitários + integração JPA/MockMvc + regressão CRUD + OpenAPI).
- `classroom-service` (`./mvnw test`): **50/50 aprovados** (unitários + `MockRestServiceServer` + integração JPA/MockMvc + regressão CRUD + OpenAPI).
- `frontend` (`npm run lint && npm test && npm run build`): **lint sem erros, 5/5 testes unitários aprovados, build concluído**.
- Validação live cross-service em PostgreSQL 16 descartável: criação de estudante, responsável, vínculo (`201`), turma, disciplina, período, professor, atribuição (`201`), matrícula validada em tempo real (`201`), estudante inexistente (`404`), `/v3/api-docs` em ambos (`200`) e `student-service` indisponível retornando `503`.
- Playwright E2E (`npm run test:e2e`) contra backends da Sprint 6 + PostgreSQL descartáveis: **2/2 cenários aprovados** sem regressões.

## Rastreabilidade de commits da branch `feature/sprint-6-academic-domain`
- `2c23436` — `docs: validate and close Sprint 5`
- `9bde294` — `docs(domain): model academic entities and service boundaries`
- `c69af09` — `feat(academic): implement subjects and academic periods`
- `9ae8038` — `feat(academic): implement teachers and teaching assignments`
- `48ee6a3` — `feat(enrollment): implement academic enrollment lifecycle`
- `70eccbc` — `feat(academic): model guardian-student relationships`
- `db6ce63` — `test(academic): validate Sprint 6 integration and regressions`

## Conhecimentos relevantes para entrevistas técnicas
- Como validar comunicação entre microsserviços em três níveis complementares: testes de contrato do cliente HTTP (`MockRestServiceServer`), testes de integração de serviço (`@MockitoBean` + H2) e smoke tests reais com bancos descartáveis simulando falha de dependência (`503`).

---

# 2026-12-16 — Auditoria técnica e endurecimento da Sprint 6 (`fix/sprint-6-validation`)

## Problema resolvido
Auditar rigorosamente a entrega integrada da Sprint 6 (`bc17790`) sob a ótica de concorrência, integridade de banco de dados, contratos REST e consistência documental, corrigindo condições de corrida (TOCTOU) e falhas `HTTP 500` em violações de restrições de banco.

## Defeitos encontrados e corrigidos
1. **Concorrência em `Enrollment` (`8316db7`)**: sem restrição única em banco nem lock pessimista em `Classroom`, requisições simultâneas podiam duplicar matrícula `ACTIVE` no mesmo `(studentId, academicPeriodId)` ou estourar `Classroom.capacity`. Corrigido com coluna `active_student_period_key` (`UNIQUE`, `NULL` em estados terminais), `@Lock(LockModeType.PESSIMISTIC_WRITE)` em `ClassroomRepository.findByIdForUpdate` (com ordenação determinística de IDs na transferência para evitar deadlock, após a chamada REST ao `student-service` para não segurar lock durante I/O de rede) e `saveAndFlush` antes da inserção na transferência.
2. **Concorrência em `TeachingAssignment` e `GuardianStudentRelationship` (`965c61e`)**: adicionadas chaves únicas anuláveis (`active_assignment_key` e `active_relationship_key`), garantindo unicidade atômica no banco sob concorrência e liberando recriação após `INACTIVE`/`REVOKED` preservando histórico.
3. **Tratamento de `DataIntegrityViolationException` (`8316db7`, `965c61e`)**: ambos os `GlobalExceptionHandler` passaram a mapear violações de unicidade e integridade referencial (ex.: `DELETE /classrooms/{id}` ou `DELETE /students/{id}` com vínculos ativos) para `HTTP 409 Conflict` em vez de `HTTP 500`.
4. **Validações complementares (`8316db7`, `965c61e`)**: `@Positive` em `CreateClassroomRequest.capacity` e nos IDs de `TeachingAssignmentRequest`; proteção em `AcademicPeriodService.update` contra encolhimento de datas que deixe atribuições ativas fora do período.

## Testes executados e resultados reais (pós-correção)
- `student-service` (`./mvnw test`): **20/20 aprovados**, 0 falhas, 0 erros, 0 ignorados.
- `classroom-service` (`./mvnw test`): **55/55 aprovados**, 0 falhas, 0 erros, 0 ignorados.
- `frontend` (`npm ci && npm run lint && npm test && npm run build`): **5/5 testes unitários aprovados**, lint sem erros, build concluído.
- Auditoria REST live em PostgreSQL 16 descartável (`edutrack-audit-student-db` e `edutrack-audit-classroom-db`): **6/6 grupos aprovados** (OpenAPI `/v3/api-docs`, CRUDs, validações `400`/`404`/`409`, testes concorrentes `Promise.all` contra PostgreSQL real para `TeachingAssignment`, `GuardianStudentRelationship`, `Enrollment` capacidade=1 e duplicidade, transferência atômica, exclusão referenciada `409` e indisponibilidade do `student-service` retornando `HTTP 503`).
- Playwright E2E (`npm run test:e2e` com PostgreSQL 16 descartável): **2/2 cenários aprovados** (`Student` e `Classroom`).

## Conhecimentos relevantes para entrevistas técnicas
- **Padrão de chave única anulável (`UNIQUE` com `NULL`)**: como garantir unicidade parcial (apenas registros `ACTIVE`) de forma portável entre PostgreSQL e H2 sem abrir brecha para condições de corrida TOCTOU.
- **Lock pessimista (`SELECT ... FOR UPDATE`) sem segurar lock durante chamadas HTTP**: validar dependências externas antes de adquirir lock de linha e ordenar locks por ID ascendente em transferências para prevenir deadlocks.
- **Ordem de flush no Hibernate (`saveAndFlush`)**: por que `INSERT` ocorre antes de `UPDATE` por padrão no flush automático e como `saveAndFlush` evita violações falsas de unicidade durante transferências transacionais.

---

# 2026-12-19 — Sprint 7 — Implementação do `activity-service`

## Problema resolvido
Implementar o terceiro microsserviço da plataforma (`activity-service`, porta `8083`, banco `activity_db` na porta `5435`) para cadastro, tipificação, agendamento e ciclo de vida de atividades e avaliações escolares, integrado via contrato REST explícito ao `classroom-service` e preparado para a Sprint 8 (`grade-service`) e Sprint 20 (agendamento de avaliações docentes).

## Conceitos técnicos empregados
- Microsserviço Spring Boot 3.5.15 / Java 21 independente com banco PostgreSQL próprio (`activity_db`) e sem relacionamentos JPA cross-database.
- Precisão numérica com `BigDecimal` para `maxScore` e `weight`, evitando erros de ponto flutuante nos cálculos de média ponderada da Sprint 8.
- Comunicação síncrona com `classroom-service` via Spring `RestClient` com timeouts configuráveis e tradução de erros (`404` -> `ResourceNotFoundException`, falha de rede/`5xx` -> `ExternalServiceUnavailableException` `503`).
- Unicidade em banco sob concorrência via chave anulável `active_activity_key` (`classroom:subject:period:dueDate:normalizedTitle`, limpa para `NULL` ao cancelar) e `DataIntegrityViolationException -> 409 Conflict`.
- Ciclo de vida explícito (`DRAFT -> PUBLISHED -> CLOSED` ou `CANCELLED`), protegendo atividades encerradas contra alteração ou cancelamento.

## Decisões arquiteturais
- Suportar associação obrigatória a `(classroomId, subjectId, academicPeriodId)` e opcional a `teachingAssignmentId`: quando informado, o serviço valida no `classroom-service` se a atribuição está `ACTIVE` e se corresponde exatamente à mesma turma, disciplina e período, prevenindo agendamento no contexto errado (requisito de IHC da Sprint 20).
- Incluir `RECOVERY` em `ActivityType`, `weight` padrão `1.00` e `dueTime` opcional para reutilizar o mesmo cadastro nas Sprints 8 e 20 sem recriar outro registro de avaliações.
- Cancelamento lógico (`DELETE /activities/{id}` -> `CANCELLED`) em vez de exclusão física para preservar histórico de notas futuras.

## Alternativas consideradas
- Usar `Double` para `maxScore` e `weight`: descartado devido a imprecisões binárias em cálculos de notas e médias.
- Armazenar `subject` como texto livre (como no rascunho inicial de `docs/endpoints.md`): descartado após a Sprint 6 para manter integridade com `subjectId`, `academicPeriodId` e `teachingAssignmentId` do `classroom-service`.

## Testes executados e resultados
- `activity-service` (`./mvnw test`): **17/17 aprovados** (`RestClassroomServiceClientTest` 4, `ActivityServiceTest` 9, `ActivityIntegrationTest` 4 — incluindo concorrência 6 threads, `400`/`404`/`503` e OpenAPI `/v3/api-docs`).
- Regressão `student-service` (`./mvnw test`): **20/20 aprovados**.
- Regressão `classroom-service` (`./mvnw test`): **55/55 aprovados**.
- Regressão `frontend` (`npm run lint && npm test && npm run build`): **5/5 aprovados**, lint sem erros, build concluído.
- Validação live em PostgreSQL 16 descartável (`edutrack-s7-classroom-db` + `edutrack-s7-activity-db`): integração real `classroom-service` (`18082`) <-> `activity-service` (`18083`), validação de `dueDate` fora do período (`400`), turma inexistente (`404`), corrida concorrente 6 requisições (1 `201` + 5 `409`), transição de status, cancelamento lógico + reagendamento, tipo `RECOVERY`, OpenAPI (`200`) e `classroom-service` parado retornando `HTTP 503`.

## Rastreabilidade de commits (`feature/sprint-7-activity-service`)
- `66e56ca` — `feat(activity): scaffold activity-service and model activity domain`
- `2df98f8` — `feat(activity): integrate classroom-service contract and activity lifecycle`
- `602a9c7` — `test(activity): add unit, client, concurrency and integration tests`

## Conhecimentos relevantes para entrevistas técnicas
- Por que usar `BigDecimal` em notas/pesos (aritmética decimal exata) e por que validar consistência entre `teachingAssignmentId` e `(classroomId, subjectId, academicPeriodId)` na borda de serviço para impedir escrita no contexto errado.

---

# 2026-12-19 — Sprint 8 — `grade-service`, Políticas Configuráveis, Boletins e Gradebook Web

## Problema resolvido
Implementar o quarto microsserviço (`grade-service`, porta `8084`, banco `grade_db` na porta `5436`) e a tela **Gradebook & Report Cards** no EduTrack Web (`/gradebook`) para lançamento de notas, trilha de auditoria (`GradeHistory`), regras configuráveis de média/pesos/arredondamento/recuperação (`GradingPolicy`) e emissão de boletins.

## Conceitos técnicos empregados
- `GradingPolicy` versionada (`policyVersion`) por período letivo ou padrão global (`active_scope_key`), eliminando notas de corte fixas em código (requisito de IHC e Sprint 17).
- Distinção rigorosa entre nota `0.00` (contabilizada na média e em `zeroCount`) e nota ausente `null` (mantida em `missingCount` e marcando boletim como `PROVISIONAL` salvo se `missingGradeAsZero=true`).
- Controle de concorrência otimista com `@Version` e `expectedVersion` (`409 Conflict` em atualizações obsoletas — prepara Sprint 17) e restrição única composta `uk_grades_student_activity(student_id, activity_id)` no banco.
- `GradeHistory` imutável gravada atomicamente na mesma transação a cada lançamento ou edição.
- Integração REST síncrona com `student-service` (`:8081`) e `activity-service` (`:8083`) com `404`/`503`.
- Cliente HTTP centralizado no frontend (`activityUrl`, `gradeUrl`) + página `/gradebook` e monitoramento dos 4 serviços em `/api-status`.

## Decisões arquiteturais
- Snapshot dos metadados imutáveis da atividade (`classroomId`, `subjectId`, `academicPeriodId`, `activityTitle`, `activityType`, `activityMaxScore`, `activityWeight`) no registro `Grade`, garantindo que consultas de média e boletim permaneçam rápidas, determinísticas e independentes de chamadas em cascata ao `activity-service`.
- Expor o resumo completo da `GradingPolicy` aplicada em cada disciplina do boletim para total transparência ao professor, estudante e responsável.

## Testes executados e resultados
- `grade-service` (`./mvnw test`): **13/13 aprovados** (`GradeClientsTest` 2, `GradeCalculationEngineTest` 8, `GradeAndReportCardIntegrationTest` 3 — incluindo zero vs. ausente, pesos, arredondamento, recuperação, `@Version` obsoleto `409`, concorrência 6 threads, `503` e OpenAPI).
- `frontend` (`npm run lint && npm test && npm run build`): **7/7 testes unitários aprovados**, lint sem erros, build concluído.
- Validação live dos **4 microsserviços simultaneamente** contra 4 bancos PostgreSQL 16 descartáveis (`edutrack-s8-*`, removidos ao final): criação de estudante, turma, disciplina, período, professor, atribuição, matrícula, atividades (`EXAM`, `ASSIGNMENT`, `RECOVERY`), política ponderada, corrida concorrente 6 threads (1 `201` + 5 `409`), lock otimista (`409`), nota `0.00` explícita (`RECOVERY_REQUIRED`), recuperação (`APPROVED`/`FINAL`), 4 entradas de `GradeHistory`, OpenAPI (`200`) e `activity-service` parado retornando `HTTP 503`.

## Rastreabilidade de commits (`feature/sprint-8-grade-service`)
- `f6d8607` — `feat(grade): scaffold grade-service with grading policies and audit history`
- `646c0ff` — `feat(grade): implement grade recording, policy calculations and report card API`
- `45d95ac` — `test(grade): add calculation edge-case, concurrency and integration tests`
- `1f7785d` — `feat(web): add gradebook and report card views with centralized API client`

## Conhecimentos relevantes para entrevistas técnicas
- Diferença entre lock otimista (`@Version` + `expectedVersion`, ideal para formulários web editados por humanos sem travar o banco) e lock pessimista (`SELECT ... FOR UPDATE`, ideal para contenção curta como capacidade de turma).
- Por que preservar `null` vs. `0.00` é crítico em sistemas educacionais (evitar reprovações indevidas por provas ainda não corrigidas).

---

# 2026-12-23 — Sprint 9 — Identity, RBAC, Resource Authorization, Grade Audit e Proteção de Dados Pessoais

## Problema resolvido
Implementar autenticação stateless baseada em JWT (`identity-service`, porta `8085`, banco `identity_db` na porta `5437`), autorização por papel (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN`) e por recurso em todos os microsserviços de domínio, trilha de auditoria atribuída ao ator em `GradeHistory`, minimização de dados pessoais (LGPD — ocultação/mascaramento de `cpf`) e integração de login no frontend React.

## Conceitos técnicos empregados
- **Spring Security stateless (`SessionCreationPolicy.STATELESS`)** com filtro `OncePerRequestFilter` verificando assinatura HMAC-SHA256 em tempo constante (`MessageDigest.isEqual`), emissor (`iss`) e expiração (`exp`).
- **BCrypt (`BCryptPasswordEncoder`)** isolado exclusivamente no `identity-service` (`user_accounts`), mantendo `Student`, `Teacher` e `Guardian` livres de senhas ou credenciais.
- **Propagação de Bearer JWT entre microsserviços** via `ClientHttpRequestInterceptor` no `RestClient`, preservando a identidade real do chamador em chamadas encadeadas (`classroom -> student`, `activity -> classroom`, `grade -> student/activity/classroom`).
- **Autorização em nível de recurso (ABAC/ownership server-side)**:
  - `TEACHER`: só cria/edita atividades e notas dentro de suas próprias atribuições ativas (`/teachers/me/assignments`).
  - `STUDENT`: restrito ao próprio perfil (`/students/me`), próprias matrículas e notas/boletins `PUBLISHED` (`publishedOnly=true` forçado no servidor).
  - `GUARDIAN`: restrito a dependentes com vínculo `ACTIVE` (`/guardians/me/students`) e notas `PUBLISHED`, com revogação imediata (`403 Forbidden`) assim que o vínculo passa para `REVOKED` ou o responsável é desativado.
- **Auditoria de alterações de notas**: `GradeHistory` grava `actorUserId`, `actorEmail` e `actorRole` a partir do `SecurityContextHolder` autenticado (nunca aceito do corpo da requisição).
- **Minimização de dados pessoais (LGPD Art. 14)**: `StudentResponse` retorna `cpf` completo apenas para `MANAGER`, `null` para `TEACHER` e mascarado (`***.***.***-XX`) para o próprio `STUDENT` e `GUARDIAN` ativo.

## Decisões arquiteturais
- **ADR-009**: Serviço dedicado `identity-service` + verificação local de JWT HS256 nos serviços de domínio (documentado em `docs/identity-and-access.md`), com nota explícita de endurecimento para produção (`APP_JWT_SECRET` via variável de ambiente / migração futura para RS256/JWKS e TLS no gateway na Sprint 12).
- **ADR-010**: Resolução de identidade estritamente server-side (`/students/me`, `/guardians/me/students`, `/teachers/me/assignments`), nunca confiando em `studentId`/`guardianId`/`teacherId` fornecidos pelo cliente para decisão de autorização.
- **ADR-011**: Auditoria imutável de notas e projeções de `StudentResponse` por perfil.

## Alternativas consideradas
- Introduzir Keycloak ou servidor OAuth2 externo nesta sprint: descartado por adicionar complexidade operacional desnecessária ao escopo atual, enquanto o padrão Bearer JWT mantém total compatibilidade futura com um OIDC/JWKS provider.
- Validar permissões apenas no frontend: descartado por ser inseguro; todas as fronteiras de acesso são aplicadas no backend e testadas com cenários de acesso não autorizado (`401`/`403`).

## Testes executados e resultados
- `identity-service` (`./mvnw test`): **6/6 aprovados** (`JwtTokenServiceTest` 2, `IdentityIntegrationTest` 4).
- `student-service` (`./mvnw test`): **24/24 aprovados** (incluindo 4 novos testes em `StudentSecurityAuthorizationTest`: `401`, redação de CPF para professor, isolamento de estudante com CPF mascarado e revogação imediata de responsável `403`).
- `classroom-service` (`./mvnw test`): **57/57 aprovados** (incluindo 2 novos testes em `ClassroomSecurityAuthorizationTest`: `401`/`403`, `/teachers/me/assignments` e isolamento de matrículas).
- `activity-service` (`./mvnw test`): **18/18 aprovados** (incluindo `ActivitySecurityAuthorizationTest`: escopo docente `403`, ocultação de `DRAFT` e bloqueio de mutação por aluno/responsável).
- `grade-service` (`./mvnw test`): **15/15 aprovados** (incluindo 2 novos testes em `GradeSecurityAndAuditTest`: auditoria de ator `TEACHER`/`MANAGER`, escopo docente `403`, `publishedOnly=true` forçado e revogação de responsável `403`).
- `frontend` (`npm run lint && npm test && npm run build`): **8/8 testes unitários aprovados**, ESLint sem erros/warnings, build Vite concluído.
- **Validação live dos 5 microsserviços simultaneamente contra 5 bancos PostgreSQL 16 descartáveis (`edutrack-s9-*`, removidos ao final)**: `401` sem token nos 5 serviços, login dos 4 perfis sintéticos, matrícula cross-service com propagação de JWT, redação de CPF para professor, bloqueio `403` de professor fora de sua atribuição, auditoria `GradeHistory` atribuindo `TEACHER` e `MANAGER`, isolamento/mascaramento de `STUDENT` com `publishedOnly=true` forçado, acesso de `GUARDIAN` apenas ao dependente ativo e bloqueio imediato `403` após revogação do vínculo no `student-service` e `grade-service`.

## Rastreabilidade de commits (`feature/sprint-9-identity-access`)
- `d66491c` — `docs(security): document Sprint 9 identity and access architecture`
- `f6bd5e2` — `feat(identity): add identity-service with BCrypt accounts and HS256 JWT authentication`
- `a9feb9b` — `feat(security): enforce JWT auth, ownership checks and PII minimization in student-service`
- `2d1a84e` — `feat(security): enforce JWT auth, role boundaries and teacher scope in classroom and activity services`
- `e6af22c` — `feat(security): enforce RBAC, guardian/student boundaries and actor-attributed grade audit in grade-service`
- `b76735a` — `feat(frontend): add sign-in page, Bearer JWT client auth and Identity Service status`

## Conhecimentos relevantes para entrevistas técnicas
- Diferença entre **autenticação (401)** e **autorização (403)**, e entre **RBAC** (controle por papel) e **autorização em nível de recurso / BOLA-IDOR defense** (impedir que um aluno ou responsável leia dados de outro estudante apenas trocando o `id` na URL).
- Como propagar contexto de segurança em arquiteturas de microsserviços sem perder o princípio do menor privilégio e como aplicar revogação imediata sem depender apenas da expiração de JWT.

---

# 2026-12-23 — Sprint 10 — Boletim+ Mobile (React Native + Expo, IHC e Acessibilidade)

## Problema resolvido
Criar o aplicativo móvel **Boletim+ Mobile** (`mobile/`) em React Native + Expo consumindo os 5 microsserviços existentes com autenticação JWT (`identity-service`), implementando fielmente os protótipos de IHC (`screenshot/boletim-plus/`) para **Estudante**, **Responsável** e **Professor**, com salvaguardas de privacidade, higiene de estado na troca de dependentes e acessibilidade WCAG 2.1 AA.

## Conceitos técnicos empregados
- **React Native 0.88 + Expo SDK 58** com suporte unificado a Android, iOS e **Expo Web** (`http://localhost:8088`, evitando colisão com `student-service` na porta `8081`).
- **CORS explícito** atualizado nos 5 microsserviços Spring Boot para aceitar `http://localhost:8088` e `http://127.0.0.1:8088` além de `http://localhost:5173`.
- **Autenticação real vs. protótipo estático**: `LoginScreen` exige e-mail + senha validados via `POST /auth/login` no `identity-service` (os cartões sintéticos apenas preenchem as credenciais de desenvolvimento local) e permite configurar o host da API para Android Emulator (`10.0.2.2`) ou Expo Go em celular físico.
- **Higiene de estado para responsáveis (`guardianReportReducer`)**: ao alternar de dependente (`Trocar aluno`), o estado anterior do boletim é limpo sincronamente (`reportCard: null`) e respostas atrasadas de requisições anteriores são descartadas por `requestToken`, impedindo vazamento visual de notas de um irmão sob o nome de outro (`docs/guardian-access-policy.md` §4.5).
- **Distinção rigorosa de vazio (`null` → `—`) vs. zero (`0,0`)**: `parseGradeInput` e `summarizeClassPerformance` preservam campos vazios como pendentes, exibindo `PROVISIONAL` vs. `FINAL` e a `GradingPolicy` vigente em cada disciplina.
- **Acessibilidade WCAG 2.1 AA**: paleta verificada matematicamente com razão de contraste `>= 4.5:1` em todos os pares de cores, alvos de toque `>= 44pt` (`>= 48pt` em botões primários) e semântica de leitor de tela (`accessibilityRole`, `accessibilityLabel`, `accessibilityHint`, `accessibilityLiveRegion`).

## Decisões arquiteturais
- Separar lógica pura de negócio/API/tema (`mobile/src/api/`, `mobile/src/domain/`, `mobile/src/theme/`) sem dependência de módulos nativos do React Native, permitindo execução instantânea e determinística de testes unitários, de contrato e de contraste via `node --test`.
- Manter navegação enxuta controlada por estado autenticável em `mobile/App.js` para garantir compatibilidade imediata com React 19 + Expo SDK 58 em Web, Android e iOS sem atrito de dependências nativas adicionais.

## Testes executados e resultados
- `mobile` (`npm test`): **10/10 aprovados** (`api.test.mjs` 3, `academicHelpers.test.mjs` 4, `accessibility.test.mjs` 3).
- `mobile` (`npx expo export --platform web`): bundle web compilado sem erros (`212 modules`, `469KB` em `mobile/dist`).
- **Validação Playwright em viewport mobile `360×800`** contra o bundle exportado (`mobile/dist`) com dados sintéticos cobrindo as 3 jornadas (**Estudante** com nota pendente `—`, **Responsável** com troca entre dois dependentes e **Professor** em *Lançar notas* + *Desempenho da turma*): **0 erros de console**, **0 erros de página** e **0 overflow horizontal** (`overflowLogin: false`, `overflowEnd: false`).
- **Regressão completa dos 5 microsserviços backend** após atualização de CORS (`./mvnw test` em H2): **123/123 aprovados** (`identity` 6, `student` 24, `classroom` 57, `activity` 18, `grade` 18).
- **Regressão `frontend`** (`npm run lint && npm test && npm run build`): **8/8 aprovados**, lint sem erros, build concluído.

## Rastreabilidade de commits (`feature/sprint-10-boletim-plus-mobile`)
- `40c239f` — `docs(mobile): validate Boletim+ IHC prototypes, journeys and accessibility targets`
- `99012b4` — `feat(cors): allow Boletim+ Expo Web origin across all five microservices`
- `214374e` — `feat(mobile): initialize Boletim+ React Native and Expo workspace`
- `5d60465` — `feat(mobile): add API client, auth context, design tokens and academic helpers`
- `37355ab` — `feat(mobile): implement authenticated Boletim+ screens for Student, Guardian and Teacher`
- `442f013` — `test(mobile): add API contract, guardian state-hygiene and WCAG accessibility tests`

## Conhecimentos relevantes para entrevistas técnicas
- Como prevenir race conditions e vazamento de dados entre perfis/dependentes em aplicativos móveis usando `requestToken` + limpeza síncrona de estado no reducer antes de iniciar o novo fetch.
- Como projetar uma arquitetura compartilhada Web + Mobile sobre os mesmos contratos REST e políticas de autorização server-side sem duplicar regras de negócio no cliente.













---

# 2026-12-24 — Sprint 11 — RabbitMQ e Notificações (`notification-service`)

## Problema resolvido
Implementar mensageria assíncrona orientada a eventos com **RabbitMQ** entre os microsserviços do EduTrack (`student-service`, `activity-service`, `grade-service` → `notification-service`), definindo eventos de publicação de notas sem vazar rascunhos (`DRAFT`), garantindo idempotência no consumo, retry com backoff exponencial + Dead-Letter Queue (DLQ) e uma API REST de notificações protegida por JWT e políticas de autorização por papel e vínculo ativo.

## Conceitos técnicos empregados
- **TopicExchange (`edutrack.events`)**: roteamento desacoplado por routing keys (`student.created`, `activity.created`, `grade.created`, `grade.published`), mantendo produtores independentes do consumidor.
- **Publicação fail-safe**: exceções de conectividade com o broker (`AmqpConnectException`) são registradas em log (`WARN`) nos produtores sem interromper a operação transacional HTTP do serviço de origem.
- **Regra de publicação de notas (`DRAFT` vs `PUBLISHED`)**: `grade-service` emite `grade.created` em toda gravação (visível apenas para staff) e só emite `grade.published` quando a nota nasce `PUBLISHED` ou transiciona de `DRAFT → PUBLISHED` em `update(...)`.
- **Desacoplamento de desserialização (`TypePrecedence.INFERRED`)**: o consumidor configura `DefaultJackson2JavaTypeMapper` com precedência `INFERRED`, evitando `ClassNotFoundException` causada pelo cabeçalho `__TypeId__` das classes de evento de cada produtor.
- **Idempotência por `eventId`**: restrição `UNIQUE` em `notifications.event_id` + checagem prévia `existsByEventId(...)` e fallback para `DataIntegrityViolationException` em entregas *at-least-once* concorrentes.
- **Retry exponencial + Dead-Letter Queue**: `retry.max-attempts=3` (`1s → 2s → 4s`) combinado com `default-requeue-rejected=false`, encaminhando mensagens inválidas ou com falha persistente para `edutrack.dlx` → `edutrack.notifications.dlq`.
- **Autorização server-side nas notificações**: `NotificationAccessPolicy` restringe `STUDENT` ao próprio `studentId` (`/students/me`), `GUARDIAN` apenas a dependentes ativos (`/guardians/me/students`, revogação imediata), `TEACHER` às suas atribuições ativas (`/teachers/me/assignments`) e `MANAGER` ao escopo total — expondo apenas `STUDENT_AND_GUARDIAN` (`grade.published`) para alunos e responsáveis.

## Decisões arquiteturais
- Adotar um envelope JSON enxuto sem `cpf` ou dados pessoais sensíveis nos eventos publicados no RabbitMQ (minimização de dados / LGPD).
- Manter construtores legados nos serviços produtores (`StudentService`, `ActivityService`, `GradeService`) delegando para os construtores `@Autowired` com o publisher, preservando 100% de compatibilidade com os testes unitários existentes.
- Provisionar banco dedicado `notification_db` (`:5438`) no `docker-compose.yml` seguindo o padrão *database-per-service* e importação de credenciais via `optional:file:../.env[.properties]`.

## Testes executados e resultados
- **Validação live com RabbitMQ (`http://localhost:15672`)**: validada a publicação real de `student.created` (`student-service`) e `activity.created` (`activity-service`) na exchange `edutrack.events` com inspeção do payload JSON em filas temporárias.
- **Regressão completa dos 6 microsserviços backend (`./mvnw test` em H2)**: **145/145 aprovados** (`identity-service` 6, `student-service` 27, `classroom-service` 57, `activity-service` 21, `grade-service` 23, `notification-service` 11).
- **Regressão Web e Mobile**: `frontend` (**8/8** + lint + Vite build) e `mobile` (**10/10**).

## Rastreabilidade de commits (`feature/sprint-11-rabbitmq-notifications`)
- `94a4def` — `feat(student): publish student.created events to RabbitMQ`
- `a472b7c` — `feat(activity): publish activity.created events to RabbitMQ`
- `f57c3a8` — `feat(grade): publish grade.created and grade.published events`
- `8d87c41` — `feat(notification): implement RabbitMQ consumer, DLQ and authorized API`

## Conhecimentos relevantes para entrevistas técnicas
- Diferença entre **Exchange**, **Binding**, **Routing Key** e **Queue** no RabbitMQ, e por que um `TopicExchange` desacopla produtores e consumidores em arquiteturas de microsserviços.
- Como lidar com entrega *at-least-once* na prática: **idempotência** com `eventId` único no banco de dados + **retry limitado** + **Dead-Letter Queue (DLQ)** para evitar *poison pills* travando o consumidor em loop infinito.
- Como evitar acoplamento de classes Java entre microsserviços Spring AMQP usando `TypePrecedence.INFERRED`.

---

# 2026-12-25 — Sprint 12 — API Gateway, Dockerização Completa, HTTPS e CI/CD

## Problema resolvido
Centralizar o ponto de entrada HTTP dos 6 microsserviços de domínio atrás de um **API Gateway** (`api-gateway`, porta `8080`), adicionar endurecimento de borda pronto para HTTPS/TLS, suportar roteamento unificado nos clientes Web e Mobile, containerizar a plataforma completa (`docker-compose.full.yml`) e automatizar a verificação contínua via **GitHub Actions**.

## Conceitos técnicos empregados
- **Spring Cloud Gateway Server WebMVC (Spring Cloud `2025.0.0` + Spring Boot `3.5.15`)**: roteamento declarativo funcional sobre Tomcat/Servlet (mesma stack dos 6 serviços de domínio, sem complexidade reativa desnecessária), com `stripPrefix(1)` de `/api/**` para cada serviço.
- **Defesa em profundidade na borda**: o gateway propaga integralmente o cabeçalho `Authorization: Bearer <token>` para que cada microsserviço continue validando assinatura JWT, papéis e ownership.
- **Observabilidade e cabeçalhos de segurança (`CorrelationAndSecurityHeadersFilter`)**: gera/propaga `X-Correlation-Id`, aplica `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer` e ativa `Strict-Transport-Security` (HSTS) automaticamente sob `X-Forwarded-Proto: https` ou `APP_HTTPS_HSTS_ENABLED=true`.
- **Resiliência de borda**: falhas de conexão com microsserviços downstream retornam JSON estruturado `503 Service Unavailable` nomeando o serviço afetado.
- **Dockerização multi-stage não-root**: Dockerfiles `eclipse-temurin:21-jdk-alpine` → `21-jre-alpine` (usuário `edutrack`) para os 7 serviços Java e `node:22-alpine` → `nginx:1.27-alpine` para o `frontend/`, orquestrados em `docker-compose.full.yml` com healthchecks de banco/RabbitMQ e perfil opcional `--profile https` (`deploy/nginx/edutrack-https.conf`).
- **CI/CD com GitHub Actions (`.github/workflows/ci.yml`)**: matriz paralela para os 7 serviços Java 21, lint/test/build do Web, testes do Mobile, `bash -n scripts/edutrack.sh` e `docker compose config`.

## Decisões arquiteturais
- Manter `docker-compose.yml` enxuto apenas para infraestrutura local (bancos + RabbitMQ) e criar `docker-compose.full.yml` separado para a stack 100% containerizada, preservando a agilidade do fluxo `./scripts/edutrack.sh start`.
- Tornar `VITE_API_GATEWAY_URL` e `EXPO_PUBLIC_API_GATEWAY_URL` opcionais nos clientes Web e Mobile, permitindo alternar entre portas diretas locais e porta única `:8080/api` sem quebrar desenvolvimento nem testes existentes.

## Testes executados e resultados
- **Regressão completa dos 7 microsserviços backend (`./mvnw test`)**: **149/149 aprovados** (`identity-service` 6, `student-service` 27, `classroom-service` 57, `activity-service` 21, `grade-service` 23, `notification-service` 11, `api-gateway` 4).
- **EduTrack Web (`frontend`)**: ESLint 0 erros, **9/9** testes unitários aprovados, build Vite concluído (`257.81 kB`).
- **Boletim+ Mobile (`mobile`)**: **11/11** testes automatizados aprovados.
- **Docker Compose & scripts**: `docker compose config` validado para `docker-compose.yml`, `docker-compose.full.yml` e perfil `--profile https`; `bash -n scripts/edutrack.sh` aprovado.

## Rastreabilidade de commits (`feature/sprint-12-api-gateway-devops`)
- `0c8928d` — `feat(gateway): implement centralized Spring Cloud API Gateway`
- `44a7ac7` — `feat(clients): add API Gateway support in web, mobile and launcher`
- `93a2727` — `chore(docker): add multi-stage Dockerfiles, full Compose stack and HTTPS edge config`
- `b500831` — `ci: add GitHub Actions workflow for all 7 services, web, mobile and Docker`

## Conhecimentos relevantes para entrevistas técnicas
- Diferença entre **API Gateway** (roteamento, CORS, headers de segurança, correlação, resiliência de borda) e autorização de domínio (defesa em profundidade nos microsserviços).
- Terminação TLS em reverse proxy (`Nginx` / Load Balancer) + `server.forward-headers-strategy=framework` + HSTS para apps Spring Boot prontos para HTTPS em produção.
- Benefícios de imagens Docker **multi-stage** e execução com usuário não-root para segurança e redução de superfície de ataque.

---

# 2026-12-25 — Sprint 13 — Learning Analytics (Indicadores Descritivos, Tendências e Qualidade de Dados)

## Problema resolvido
Disponibilizar indicadores descritivos de desempenho, tendências de evolução entre períodos letivos e checagens de qualidade de dados no `grade-service` (`/analytics/**`), roteados pelo `api-gateway` (`/api/analytics/**`) e visualizados no painel autorizado `/analytics` do EduTrack Web, preservando o isolamento de privacidade por papel e vínculo ativo.

## Conceitos técnicos empregados
- **Motor estatístico descritivo (`LearningAnalyticsEngine`)**: cálculo determinístico em `BigDecimal` de média, mediana (amostras pares e ímpares), mínimo, máximo, faixas da `GradingPolicy` vigente (`abovePassingCount`, `recoveryRangeCount`, `belowRecoveryCount`) e taxa de aprovação.
- **Higiene estatística (`null` vs `0.00`)**: lançamentos ausentes (`null`) nunca são convertidos para zero — são excluídos das médias e contabilizados em `missingCount`, enquanto zeros explícitos (`0.00`) entram nas médias e são sinalizados separadamente em `zeroCount`.
- **Tendências por período letivo**: ordenação cronológica por `academicPeriodId` com cálculo de `deltaFromPreviousPeriod` e classificação em `BASELINE`, `IMPROVING` (`>= +0.20`), `STABLE` e `DECLINING` (`<= -0.20`).
- **Checagens de qualidade de dados (`DataQualityReport`)**: mede completude (`completenessRatePercent`), taxa de publicação (`publicationRatePercent`), rascunhos não publicados (`unpublishedDraftCount`), aviso de amostra pequena (`smallSampleWarning` quando `gradedCount < 5`), `qualityStatus` (`GOOD`, `NEEDS_ATTENTION`, `INSUFFICIENT_DATA`) e mensagens acionáveis.
- **Autorização em profundidade**: `/analytics/overview` e `/analytics/data-quality` são restritos a `MANAGER` (escopo completo) e `TEACHER` (filtrado às atribuições ativas em `classroom-service`), retornando `403 Forbidden` para `STUDENT` e `GUARDIAN`. `/analytics/students/{studentId}/trends` permite acompanhamento individual (com `publishedOnly=true` obrigatório e bloqueio imediato após revogação de responsável).
- **Painel Web acessível (`/analytics`)**: cards de KPI, barras de distribuição com `role="progressbar"` + texto e percentual, tabelas de tendência por período e disciplina, e painel de qualidade de dados.

## Decisões arquiteturais
- Manter Learning Analytics dentro do `grade-service` em vez de criar um oitavo microsserviço com banco duplicado, evitando complexidade desnecessária, garantindo consistência imediata com `GradingPolicy` e reutilizando integralmente `GradeAccessPolicy`.

## Testes executados e resultados
- **Regressão completa dos 7 microsserviços backend (`./mvnw test`)**: **156/156 aprovados** (`identity-service` 6, `student-service` 27, `classroom-service` 57, `activity-service` 21, `grade-service` 30, `notification-service` 11, `api-gateway` 4).
- **EduTrack Web (`frontend`)**: ESLint 0 erros, **10/10** testes unitários aprovados, build Vite concluído (`268.34 kB`).
- **Boletim+ Mobile (`mobile`)**: **11/11** testes automatizados aprovados.

## Rastreabilidade de commits (`feature/sprint-13-learning-analytics`)
- `ae0381e` — `feat(analytics): implement descriptive performance indicators, trends and data quality checks`
- `00579ee` — `feat(gateway): route /api/analytics to grade-service`
- `88f959f` — `feat(frontend): add authorized Learning Analytics dashboard and API client`

## Conhecimentos relevantes para entrevistas técnicas
- Por que distinguir `null` (dado ausente) de `0.00` (nota zero real) é crítico em sistemas educacionais e pipelines analíticos.
- Como projetar endpoints analíticos respeitando **RBAC + autorização em nível de recurso (BOLA/IDOR defense)** para que relatórios agregados nunca vazem dados de turmas ou estudantes não autorizados.

## 2026-12-26 — Validação inicial da turma e do lançamento de notas (#36)

Na revisão 8e92d09, o gestor matriculou um estudante, atribuiu um professor e cancelou a matrícula sem apagar o histórico. O professor acessou o Gradebook pelo menu e pela rota direta. A nota 8 permaneceu como rascunho após recarregar a página.

A execução usou cinco serviços Spring Boot e bancos H2 descartáveis. O [relatório com capturas e roteiro de reprodução](qa-classroom-36.md) registra o escopo e os limites. A issue permanece aberta para repetir o fluxo após #34, #33 e #35.

## 2026-12-26 — Cadastro acadêmico de professores (#34)

O gestor passou a cadastrar professores em Teachers → Add Teacher. O diretório mostra o código funcional e o ID necessário à atribuição atual. A seleção por nome permanece na #33. O formulário envia somente campos acadêmicos e preserva os valores quando a API recusa uma duplicidade.

A validação no Chromium confirmou a atribuição após recarregar, as duas respostas 409 e o bloqueio dos demais perfis. O [roteiro e as capturas](teacher-registration.md) documentam o teste com cinco serviços e H2. A #36 continua aberta para a revisão após #33 e #35.

## 2026-12-26 — Atribuições por nome e cadastros independentes (#33 e #35)

O gestor distingue homônimos pelo código funcional. O navegador envia o ID do professor selecionado ao contrato existente. Disciplinas e períodos ganharam páginas próprias. Ao abrir um período pela turma, a escola e o ano ficam preenchidos e protegidos contra alteração acidental.

O [roteiro de validação](academic-setup.md) inclui os resultados de duas atribuições com homônimos e os casos de erro. A galeria do README usa capturas de navegador com dados sintéticos e aponta para os quadros editáveis do [EduTrack Web no Figma](https://www.figma.com/design/efHN7QRm0pOxsoJZnoC5vr).

---

# 2026-12-26 — Sprint 15 — Accessible Web Navigation and Sign-In (#12)

## Problema resolvido
Separar a navegação principal do EduTrack Web por papel (`MANAGER`, `TEACHER`, `STUDENT`, `GUARDIAN` e visitante deslogado), implementar marcos semânticos WCAG 2.2 AA com *skip link* e foco visível por teclado, tornar o login acessível com validação ligada aos campos e toggle de senha, e entregar telas iniciais orientadas à tarefa (como **My Classes** para o professor) sem exigir privilégios administrativos.

## Conceitos técnicos empregados
- **Navegação orientada ao papel (`frontend/src/navigation/roleNavigation.js`)**: função pura desacoplada do React permitindo cobertura unitária completa de menus por papel, títulos por rota (`document.title`) e proteção de redirecionamento (`getSafeReturnPath`).
- **Acessibilidade WCAG 2.2 AA**: `<header>`, `.skip-link` (`Tab` + `Enter` → `<main id="main-content" tabIndex={-1}>`), `<nav aria-label="Main navigation">` com `:focus-visible` de alto contraste (`#56d6c6`), `<footer>` para links operacionais (`API Status`), `aria-live="polite"` para anúncios de rota e alvos de toque `>= 36px` / `>= 44px`.
- **Login acessível (`LoginPage.jsx`)**: `aria-invalid`, `aria-describedby` conectando erros aos inputs, foco automático no primeiro campo inválido, botão `Show`/`Hide` (`aria-pressed`, `aria-controls`), preservação do e-mail em falha de autenticação e retorno ao destino solicitado via `location.state.from`.
- **Tela inicial por papel (`Dashboard.jsx`)**: `SignedOutHome` sem ruído `401`, `ManagerHome`, `TeacherHome` (**My Classes** via `GET /teachers/me/assignments` com retry), `StudentHome` (**My Progress**) e `GuardianHome` (**My Dependents**).

## Testes executados e resultados
- `frontend`: `npm run lint` (0 erros), `npm test` (**17/17 aprovados** — `api.test.js` 14 + `navigation.test.js` 3), `npm run build` (`295.69 kB`).
- `mobile`: `npm test` (**11/11 aprovados**).
- **Playwright E2E (`frontend/tests/sprint15-navigation.e2e.js`)** em Chromium real: **1/1 aprovado** (0 `pageerror`), validando skip link, validação acessível + toggle de senha, navegação 100% por teclado de `TEACHER` até `/gradebook`, separação de menus dos 4 perfis, retorno ao destino pós-login e **0 overflow horizontal** em `320×768`, `360×768`, `1015×954` e `1366×768`.

## Rastreabilidade de commits (`feature/sprint-15-accessible-navigation-signin`)
- `d9ec460` — `feat(web): implement role-based accessible navigation, skip link and landmarks`
- `6fa0af3` — `feat(web): upgrade accessible Sign-In and role-specific home workspaces`
- `48a1d94` — `test(web): add Sprint 15 navigation unit tests and Playwright keyboard E2E`

---

# 2026-12-26 — Sprint 16 — Teacher Workspace and Class Switching (#13)

## Problema resolvido
Entregar o **Teacher Workspace** (`/workspace` e `/workspace/:assignmentId`) permitindo que professores alternem entre turmas atribuídas semelhantes (ex.: `8º A` em escolas diferentes ou duas disciplinas na mesma turma) em um único passo (**Flow F05**), mantendo o módulo aberto, limpando linhas antigas sincronamente, ignorando respostas HTTP atrasadas e protegendo edições não salvas com diálogo acessível.

## Conceitos técnicos empregados
- **Higiene de estado em troca de contexto (`frontend/src/domain/teacherWorkspaceState.js`)**: reducer puro com `requestToken` monotônico + `AbortController`, limpeza síncrona de `roster`, `activities`, `grades` e `analytics` no `REQUEST_SWITCH_CLASS` e preservação do `activeModule` (`grades`, `roster`, `activities`, `analytics`).
- **Desambiguação de contexto (`formatAssignmentContext`)**: rótulo completo `School · Grade Class (Shift, Year) — Subject (Code) · Period (Code)` exibido no seletor e na barra de contexto persistente.
- **Guarda de alterações não salvas (`isDirty` + diálogo acessível)**: diálogo `role="dialog"` (`aria-modal="true"`) focando **Stay and keep editing**, cancelando com `Escape` (retornando foco ao seletor) e limpando explicitamente em **Discard edits and switch class** + proteção `beforeunload`.
- **Abas acessíveis por teclado (`role="tablist"` / `ArrowLeft` / `ArrowRight`)** e drill-down contextual para `/gradebook?classroomId=&subjectId=&academicPeriodId=&assignmentId=`.

## Testes executados e resultados
- `frontend`: `npm run lint` (0 erros), `npm test` (**20/20 aprovados**: `api.test.js` 14 + `navigation.test.js` 3 + `workspace.test.js` 3), `npm run build` (`318.40 kB`).
- `mobile`: `npm test` (**11/11 aprovados**).
- **Playwright E2E em Chromium real**: **2/2 aprovados** (`sprint15-navigation.e2e.js` + `sprint16-workspace.e2e.js`, 0 `pageerror`), validando resposta atrasada ignorada entre `NORTH 8th Grade A` e `SOUTH 8th Grade A`, persistência da aba `Roster`, diálogo `Escape`/`Discard` e 0 overflow em `360px`, `1015×954` e `1366×768`.

---

## 2026-12-26 — Sprint 17: Recuperação de Rascunhos, Lançamento por Teclado, Conflito `409` e Publicação Deliberada (Issue #14)

- **Problema resolvido**: Evoluir a aba `Grades` do **Teacher Workspace** de um formulário individual para uma grade completa da turma orientada a teclado (`Enter`, `ArrowDown`, `ArrowUp`), com rascunhos locais isolados por usuário/atribuição/avaliação, recuperação após queda ou reload, reconciliação de conflito de versão (`409` entre Web e Boletim+ Mobile) sem perda da digitação e fluxo explícito de publicação com diálogo de confirmação.
- **Decisões arquiteturais**:
  - **Isolamento de rascunhos (`frontend/src/domain/gradeDraftStore.js`)**: chave `edutrack_grade_draft:${userId}:${assignmentId}:${activityId}` em `localStorage`, limpa automaticamente no logout (`clearAuthSession`) e ao descartar alterações na troca de turma (`clearAssignmentDrafts`).
  - **Estados explícitos sem desmontar a grade (`UPSERT_GRADE`)**: cada nota confirmada pelo servidor atualiza `state.grades` no reducer em memória, mantendo intactos banners de erro ou caixas de reconciliação `409` de outros alunos da mesma turma.
  - **React 19 ESLint limpo**: uso de subcomponente `<ClassGradeGridBody key={`${userId}:${assignmentId}:${effectiveActivityId}`} />` com inicialização preguiçosa em `useState(() => ...)`, eliminando `setState` síncrono dentro de `useEffect`.
  - **Reconciliação otimista (`409 Conflict`)**: `client.js` anexa `err.status = response.status`; ao receber `409`, a grade busca a versão atual via `GET /grades/{id}`, preserva o valor digitado pelo professor e oferece `Keep server value` ou `Save my value (vN)`.
- **Testes executados**:
  - `npm run lint`: 0 erros, 0 alertas.
  - `npm test`: **25/25 aprovados** (5 novos testes em `frontend/tests/gradeDraft.test.js`).
  - `npm run build`: build Vite limpo.
  - **Playwright E2E em Chromium real**: **3/3 aprovados** (`sprint15-navigation.e2e.js`, `sprint16-workspace.e2e.js`, `sprint17-grading.e2e.js`, 0 `pageerror`).
- **Conhecimentos para entrevistas técnicas**: optimistic locking end-to-end (`@Version` + `409` + reconciliação de UI), distinção entre dado provisório local e dado confirmado no servidor, prevenção de vazamento de PII em `localStorage` no logout e acessibilidade de grades de entrada por teclado.

---

## 2026-12-26 — Sprint 14 Review: Exploração de IA e Decisão de Adiamento (Issue #11 / ADR 0002)

- **Problema resolvido**: Executar o gate de governança pós-Sprint 17 previsto em `docs/platform-capabilities.md` para decidir, com critérios objetivos, se funcionalidades de IA deveriam entrar em implementação agora ou permanecer adiadas.
- **Decisão arquitetural ([ADR 0002](adr/0002-ai-exploration-decision.md))**: **DEFER** (adiamento explícito de código de IA até após a Sprint 23). Os indicadores descritivos de notas já são 100% determinísticos e auditáveis (Sprint 13), enquanto fluxos operacionais críticos (calendário letivo, frequência diária, diário de aulas, planos BNCC e fechamento de bimestre — Sprints 18–23) ainda não existem. Além disso, dados de menores exigem proteção estrita sob a LGPD (Art. 14), proibindo envio de PII a provedores externos de inferência e exigindo supervisão humana obrigatória.
- **Entregáveis**: `docs/adr/0002-ai-exploration-decision.md`, `docs/sprint-14-ai-exploration.md` e atualização do roadmap no `README.md`. Nenhum código de IA foi introduzido.
- **Conhecimentos para entrevistas técnicas**: governança de IA responsável em EdTech, LGPD para menores, princípio "determinístico antes de probabilístico", e uso de ADRs para registrar decisões conscientes de *não construir* (*explicit non-goals*).

---

## 2026-12-26 — Sprint 18: Calendário Escolar e Reposições / Sábados Letivos em Lote (Issue #15)

- **Problema resolvido**: Implementar gestão de calendário escolar (feriados, recessos, dias letivos especiais, reuniões pedagógicas, janelas de avaliação e sábados letivos em lote) com pré-visualização de destinos e conflitos antes de confirmar (Fluxo `F07`), herança de eventos da escola por turma e fronteira explícita de leitura para docentes/alunos/responsáveis.
- **Decisões arquiteturais**:
  - **Limites de serviço preservados**: `SchoolCalendarEvent` vive no `classroom-service` (`classroom_db`), ao lado de `AcademicPeriod` e `Classroom`, evitando um novo microsserviço desnecessário e garantindo integridade referencial local.
  - **Unicidade ativa + cancelamento lógico**: coluna `active_scope_key` única (`periodId:scope:date:type`) anulada no `DELETE /calendar-events/{id}` (`active = false`), preservando histórico e permitindo reagendar após cancelamento.
  - **Preview + escrita atômica (`POST /calendar-events/batch-makeup/preview` e `/batch-makeup`)**: detecta duplicidades, incompatibilidade de ano/escola e conflito com `HOLIDAY`/`RECESS` da escola antes de gravar; com `skipConflicts=false` bloqueia qualquer escrita parcial (`409 Conflict`).
  - **Separação semântica**: toda resposta declara explicitamente `countsAsAttendance: false` e `countsAsLessonJournal: false` — calendário não implica presença nem conteúdo ministrado.
  - **Gateway e Web**: rota `/api/calendar-events/**` adicionada no `api-gateway` e página acessível `/calendar` no `EduTrack Web` (gestor com abas Lote/Individual + pré-visualização; professor somente leitura).
- **Testes executados**:
  - `classroom-service`: **63/63 aprovados** (+6 novos testes unitários e de integração cobrindo regras de data/sábado/período fechado, conflito com feriado da escola, lote atômico, herança de escola, soft-cancel e RBAC `401`/`403`).
  - `api-gateway`: **4/4 aprovados** (incluindo `/api/calendar-events`).
  - `frontend`: ESLint limpo, **26/26 testes unitários**, build Vite limpo e **4/4 testes Playwright E2E em Chromium real** (`sprint15`–`sprint18`, 0 `pageerror`, 0 overflow em `320px`, `360px`, `1015×954` e `1366×768`).
- **Conhecimentos para entrevistas técnicas**: dry-run/preview APIs para operações em lote seguras, atomicidade transacional contra gravações parciais, herança hierárquica (escola -> turma) em consultas REST e cancelamento lógico com chave única parcial lógica.

---

## 2026-12-27 — Sprint 19: Chamada Diária e Grade de Frequência por Período (Issue #16)

- **Problema resolvido**: Implementar controle de frequência diária (`F01`) e grade de frequência do período letivo (`F02`) integrados ao Teacher Workspace (`/workspace`), com isolamento por atribuição docente, bloqueio em feriados/períodos fechados, cálculo determinístico no servidor por aulas ministradas (`TEACHING_PERIODS`) e resumo autorizado para estudantes e responsáveis.
- **Decisões arquiteturais**:
  - **Co-localização no `classroom-service`**: `AttendanceSession` e `AttendanceRecord` ficam em `classroom_db` junto de `TeachingAssignment`, `Enrollment` e `SchoolCalendarEvent`, validando matrículas ativas e feriados localmente em uma única transação sem acoplamento síncrono extra.
  - **Regra configurável no servidor**: percentual mínimo (`edutrack.attendance.minimum-percentage`, padrão `75.00%`), unidade do denominador (`TEACHING_PERIODS`) e fórmula explícita são retornados na API — nunca hard-coded na interface.
  - **Isolamento estrito por data**: `PUT /attendance/assignments/{id}/daily` e `POST .../daily/bulk` atualizam somente o dia alvo, preservando as demais datas intactas.
  - **Segurança granular (`ClassroomAccessPolicy.assertCanAccessTeachingAssignment`)**: apenas `MANAGER` e o `TEACHER` titular da atribuição acessam/editam a chamada; `GET /attendance/students/{id}/summary` aplica isolamento de estudante e responsável ativo (`403` fora do escopo).
- **Testes executados**:
  - `classroom-service`: **66/66 aprovados** (+3 novos testes em `AttendanceServiceTest` e `AttendanceIntegrationTest`).
  - `api-gateway`: **4/4 aprovados** (incluindo `/api/attendance/**`).
  - `frontend`: ESLint limpo, **27/27 unitários**, build Vite limpo e Playwright E2E `sprint19-attendance.e2e.js` aprovado em Chromium real com 0 `pageerror` e 0 overflow em `320px`, `360px`, `1015×954` e `1366×768`.
- **Conhecimentos para entrevistas técnicas**: modelagem mestre-detalhe com upsert idempotente evitando violações de unique constraint no flush do Hibernate, cálculo de frequência baseado em períodos letivos vs dias, e tabelas 2D acessíveis com coluna sticky contida sem overflow de página.

---

## 2026-12-27 — Sprint 20: Diário de Aulas, Cópia Revisada (`F04`) e Agendamento de Avaliações (`CW04`) (Issue #17)

- **Problema resolvido**: Completar o fluxo diário docente no Teacher Workspace com registro/edição de diário de aulas (`DRAFT`/`RECORDED`), cópia revisada de conteúdos para turmas e datas escolhidas com pré-visualização de conflitos (`F04`) e agendamento completo de avaliações (`DRAFT` → `PUBLISHED` → `CLOSED` / cancelamento lógico com confirmação) integrado ao calendário escolar (`CW04`/`R06`).
- **Decisões arquiteturais**:
  - **Cópia segura como `DRAFT` por padrão**: `POST /lesson-journals/{sourceId}/copy/preview` e `/copy` gravam cópias como `DRAFT` (com rastreabilidade `copiedFromEntryId`) para garantir que copiar um plano nunca registre silenciosamente uma aula não ministrada.
  - **Autorização em cada destino**: a cópia verifica `ClassroomAccessPolicy.assertCanAccessTeachingAssignment` tanto na origem quanto em cada turma de destino (`403` se um docente tentar copiar para turma de outro professor).
  - **Integração entre microsserviços sem acoplamento de banco**: o diário de aulas permanece no `classroom-service` (`classroom_db`), enquanto o agendamento de avaliações no Teacher Workspace consome diretamente `POST/PUT/PATCH/DELETE /activities` do `activity-service` (`:8083`) e exibe alertas do calendário escolar (`classroom-service`) para a data de entrega selecionada.
- **Testes executados**:
  - `classroom-service`: **69/69 aprovados** (+3 novos testes em `LessonJournalServiceTest` e `LessonJournalIntegrationTest`).
  - `api-gateway`: **4/4 aprovados** (`Map.ofEntries` cobrindo 11 rotas incluindo `/api/lesson-journals/**`).
  - `frontend`: ESLint limpo, **28/28 unitários**, build Vite limpo e Playwright E2E (`sprint19-attendance.e2e.js` + `sprint20-journal-scheduling.e2e.js`) em Chromium real com 0 `pageerror` e 0 overflow em `320px`, `360px`, `1015×954` e `1366×768`.
- **Conhecimentos para entrevistas técnicas**: rastreabilidade de cópia (`copiedFromEntryId`), dry-run de operações em lote com verificação de ownership por item, orquestração client-side entre domínios independentes (`classroom-service` + `activity-service`) e separação estrita entre rascunho de planejamento e aula efetivamente ministrada.

---

## 2026-12-27 — Sprint 21: Planos de Ensino Reutilizáveis e Catálogo BNCC (Issue #18)

- **Problema resolvido**: Disponibilizar busca estruturada de habilidades da BNCC (`/bncc-skills`) e planos de aula reutilizáveis (`/teaching-plans`, privados ou compartilhados com a escola) integrados ao Teacher Workspace, garantindo que aplicar um plano em turmas/datas crie **somente rascunhos (`DRAFT`)** no diário de aulas.
- **Decisões arquiteturais**:
  - **Catálogo BNCC idempotente (`BnccCatalogSeeder`)**: semeia 14 habilidades reais da BNCC no startup do `classroom-service` sem duplicar em reinícios e permite ampliação por `MANAGER`.
  - **Invariante de domínio**: `POST /teaching-plans/{planId}/apply` gera exclusivamente entradas `DRAFT` (`createsDraftOnly: true`, `recordsTaughtLesson: false`) validando ownership em cada atribuição de destino (`403` para turma de outro docente).
- **Testes executados**: `classroom-service` **70/70**, `api-gateway` **4/4**, `frontend` ESLint 0 erros + **29/29 unitários** + build Vite + Playwright E2E `sprint21-teaching-plans.e2e.js` em Chromium real (0 `pageerror`, 0 overflow).

---

## 2026-12-27 — Sprint 22: Fechamento do Diário de Classe e Lembretes Acionáveis (Issue #19 / CW05)

- **Problema resolvido**: Implementar o fluxo explícito de fechamento do diário de classe (`OPEN -> SUBMITTED -> CLOSED`), bloqueio de escrita pós-fechamento, reabertura auditada pelo diretor com justificativa obrigatória e lembretes acionáveis com navegação direta para a aba correspondente (`R07`/`CW05`).
- **Decisões arquiteturais**:
  - **Checklist vivo no servidor**: bloqueadores (sem chamada, rascunhos `DRAFT` pendentes no diário de aulas, zero aulas registradas) impedem submissão (`400`); alertas de frequência abaixo do mínimo e datas sem diário orientam a revisão antes do fechamento.
  - **Trava server-side**: `AttendanceService` e `LessonJournalService` consultam `ClassDiaryClosureRepository` e bloqueiam alterações em diários `CLOSED` (ou `SUBMITTED` para professores).
- **Testes executados**: `classroom-service` **71/71**, `api-gateway` **4/4**, `frontend` ESLint 0 erros + **30/30 unitários** + build Vite + Playwright E2E `sprint22-diary-closure.e2e.js` em Chromium real (0 `pageerror`, 0 overflow).

---

## 2026-12-27 — Sprint 23: Relatórios Acessíveis de Frequência e Diário de Classe (Issue #20 / F08)

- **Problema resolvido**: Concluir o roadmap de 23 sprints com visualização prévia verificada antes da exportação (`F08`), exportação em **CSV UTF-8 seguro contra formula injection** e **HTML semântico acessível** (`<caption>`, `<th scope="col">`, escape XSS), impressão limpa (`@media print`) e minimização LGPD (sem CPF, endereço, telefone ou PII de responsáveis).
- **Testes executados (regressão total da plataforma)**:
  - **7 microsserviços backend**: **171/171 aprovados** (`identity` 6, `student` 27, `classroom` 72, `activity` 21, `grade` 30, `notification` 11, `api-gateway` 4).
  - **EduTrack Web**: ESLint 0 erros, **31/31 unitários**, build Vite limpo e **5/5 suítes Playwright E2E (Sprints 19–23)** aprovadas em Chromium real (0 `pageerror`, 0 overflow em `320px`, `360px`, `1015×954` e `1366×768`).
  - **Boletim+ Mobile**: **11/11 aprovados**.

## 2026-12-27 · Orbit role portals

[Design and reproduction](orbit.md). The class list now opens existing grade and attendance modules directly. Readers use an English report flow scoped to the signed-in student or selected active dependent. The manager experience is unchanged. Local lint and build passed, as did 31 frontend tests. The initial browser run passed 8 of 10. Calendar and journal tests checked disabled state before the new preview arrived. Waiting for button actionability without submitting fixed both timing races. The second run passed 10 of 10, including the Sprint 23 mocked report flow. Six synthetic browser captures accompany the README.

---

## 2026-12-27 — Boletim+ IHC Hardening (P0/P1) e Evolução de Contratos de Backend (`feat/ihc-boletim-plus-hardening`)

- **Problema resolvido**: Incorporar no código real do EduTrack os achados P0/P1 da auditoria de IHC do Boletim+ (prevenção de presença falsa por padrão, sincronização de data entre Frequência e Conteúdos, resumo de erros focável padrão GOV.UK, modo computador compartilhado, supervisão somente leitura, transparência no cálculo da média e unificação em `pt-BR`) junto com as evoluções de contrato em `classroom-service`, `grade-service` e `api-gateway`.
- **Decisões arquiteturais**:
  - **`classroom-service`**: adicionados `referenceWeekday`, `replacesDate` e chave única ativa `activeReplacesKey` em `SchoolCalendarEvent` (impedindo duplicidade de reposições da mesma data sem apagar histórico ao cancelar), além de `GET /reports/supervision/overview` restrito a `MANAGER` sob `@Transactional(readOnly = true)`.
  - **`grade-service` + `api-gateway`**: adicionados `excused` (ausência justificada na avaliação, distinta de `null` pendente e de `0,00`, excluída do denominador da média mesmo quando `missingGradeAsZero=true`), cabeçalho `Idempotency-Key` em `POST /grades` (liberado no CORS do serviço e do gateway) e `GradeBatchService` (`POST /grades/batch`, sem transação global compartilhada, retornando `207 Multi-Status` em sucesso parcial para preservar todas as notas confirmadas).
  - **`frontend`**: `ClassAttendancePanel` agora inicia alunos sem chamada em `UNRECORDED` (*Sem registro*) com prévia + desfazer na ação coletiva; `TeacherWorkspacePage` compartilha `selectedLessonDate` entre Frequência e Conteúdos; `ClassGradeGrid` exibe 4 contadores de persistência, resumo de erros focável com links âncora `#score-{id}`, envio em lote com `Idempotency-Key`, ausência justificada e colagem por matrícula; `LoginPage` + `client.js` implementam modo *Computador compartilhado* (0 gravações em `localStorage`); `Dashboard` adiciona o painel read-only de Supervisão; `Portal` e `GradebookPage` adicionam *"Como minha média foi calculada?"*; interface principal unificada em `pt-BR`.
- **Testes executados**:
  - `classroom-service`: **74/74 aprovados** (+2 novos testes de integração: reposição `referenceWeekday`/`replacesDate` com bloqueio de duplicidade e supervisão read-only com 0 escritas de frequência).
  - `grade-service`: **32/32 aprovados** (+2 novos testes: `excused` no motor de cálculo, idempotência via `Idempotency-Key` e lote parcial `207 Multi-Status`).
  - `api-gateway`: **4/4 aprovados**.
  - `frontend`: `eslint .` (0 erros/warnings), **34/34 testes unitários** aprovados e `vite build` concluído com sucesso.
- **Ressalvas honestas**: validação em PostgreSQL real, suítes Playwright completas com backend em execução, testes em leitor de tela real (NVDA/VoiceOver) e sessões moderadas com usuários humanos permanecem como validação complementar pendente.

---

## 2026-12-27 — Issue #44: Isolamento de erros 401/403 por recurso no Diário do Professor e importação de `.env` no `classroom-service`

- **Problema resolvido**: Professores autenticados recebiam `"Authentication required"` ao abrir a aba **Frequência** no `TeacherWorkspacePage` quando qualquer requisição paralela do `Promise.all` (como `activity-service` ou `grade-service`) falhava, ou quando `.env` definia `APP_JWT_SECRET` diferente do default (ignorado apenas pelo `classroom-service`).
- **Causas raiz corrigidas**:
  1. `classroom-service/src/main/resources/application.properties` era o único dos 7 serviços sem `spring.config.import=optional:file:../.env[.properties]`. Adicionada a importação opcional para garantir consistência de `APP_JWT_SECRET` e `APP_JWT_ISSUER` com `identity-service` e os demais serviços.
  2. `TeacherWorkspacePage.jsx` usava `Promise.all([getRoster, getActivitiesFiltered, getGradesFiltered, getAnalyticsOverview])`, derrubando todos os módulos (incluindo Frequência, Conteúdos, Planos, Estudantes e Relatórios) diante de falha em um serviço não requerido. Substituído por `Promise.allSettled` com isolamento em `resourceErrors` (`teacherWorkspaceState.js`) e classificação explícita `classifyHttpError` diferenciando **HTTP 401** (sessão expirada/token rejeitado, exibindo ação direta *Entrar novamente*) de **HTTP 403** (acesso negado para o módulo específico, preservando o restante do workspace).
  3. Verificado encaminhamento do cabeçalho `Authorization: Bearer` pelo `api-gateway` em todas as rotas docentes (ampliado `ApiGatewayIntegrationTest` com `/api/teachers/me/assignments` e `/api/classrooms/1/enrollments`).
- **Testes executados**:
  - `frontend`: `eslint .` limpo, **35/35** unitários (+1 regressão Issue #44 em `workspace.test.js`), `vite build` limpo e **3/3** Playwright E2E no Chromium real (incluindo regressão Issue #44 comprovando Frequência acessível sob `401` em atividades e `403` em notas).
  - `api-gateway`: **4/4** aprovados; `classroom-service`: `ClassroomSecurityAuthorizationTest` e `AttendanceIntegrationTest` aprovados.

---

## 2026-12-27 — `grade-service` PostgreSQL Upgrade Fix (`8f2caf4`) & Development Cycle II Planning Baseline

- **Operational bug fixed (`fix/grade-excused-default-and-error-dispatch`, merged to `main` as `df95fc3`)**:
  - **Symptom**: Running `scripts/seed-demo-data.py` failed at step `4/5` against local `grade-service` with `HTTP 401 Unauthorized (Authentication required)` on `path: "/error"`.
  - **Root causes**:
    1. Adding `@Column(nullable = false) private boolean excused = false;` in `Grade.java` caused Hibernate `ddl-auto=update` to emit `alter table if exists grades add column excused boolean not null` without a column default, which PostgreSQL rejected against populated `grades` rows (`ERROR: column "excused" of relation "grades" contains null values`). Subsequent `SELECT` queries threw `column g1_0.excused does not exist`.
    2. `grade-service`'s `SecurityConfig` lacked `.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()`, causing Tomcat's internal `/error` dispatch for the unhandled 500 error to be intercepted and masked as `401 Unauthorized`.
  - **Fix & verification**: Added `columnDefinition = "boolean default false"` on `Grade.excused` and `.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` in `grade-service` `SecurityConfig`. Verified `grade-service` **32/32** automated tests, confirmed live PostgreSQL `public.grades` added `excused boolean not null default false` preserving existing rows, and confirmed `python3 scripts/seed-demo-data.py` completed `5/5` cleanly. This incident is recorded as live evidence in `docs/technical-debt-register.md` (TD-02) justifying Flyway versioned migrations in Sprint 28 (`#85`).
- **Development Cycle II Planning (Production Readiness, Reliability & Product Maturity)**:
  - Conducted a full repository, configuration, CI, and GitHub audit against `main` (`df95fc3`), classifying every area honestly (including confirming Sprint 14 AI Exploration remained formally deferred via closed Issue `#11` and ADR 0002, reconciled as Sprint 35 `#56`).
  - Provisioned the complete Cycle II backlog on GitHub: **36 labels**, **12 milestones** (Sprints 24–35), **14 Epics** (`#45`–`#58`), and **78 detailed child issues** (`#59`–`#136`, **542** checklist tasks, **379 Story Points**), with **78/78 native GitHub Sub-Issues** linked and real `#number` cross-dependencies.
  - Documented the verified OAuth token limitation preventing automated GitHub Project v2 creation (`project`/`read:project` scope absent) along with reproducible fallback CLI commands in `docs/roadmap-cycle-2.md`.
  - Authored 15 new English planning documents under `docs/` and synchronized `README.md` on documentation-only branch `docs/development-cycle-2-roadmap` (no future sprint code implemented, no paid cloud infrastructure provisioned, no future implementation issues closed).

---

## 2026-12-31 — Education Network Backlog (`#138`–`#148`) & Sprint 24 Completion (`#45`, `#59`–`#65`)

- **New backlog items added**: Created Epic [#138](https://github.com/telicoscience/EduTrack-Microservices/issues/138) (*Education Network Management & Public-Sector Capabilities*) with 10 linked native sub-issues (`#139`–`#148`, 37 tasks, 82 SP) covering multi-school HTTPS demo, LGPD operational audit/encryption/lockout/offboarding, INEP Educacenso export, online pre-enrollment/waitlist/transfers, verifiable PDF school documents (referencing community PDF/UA-1 feedback on `#117`), Early Childhood BNCC descriptive reports & EJA, BNCC diagnostic skill maps & reinforcement tracks, school transport vs attendance cross-checks, Boletim+ family communication, and multi-school network management dashboard with `< 75%` attendance alerts.
- **Sprint 24 (`#45`) — Engineering Audit & Technical Debt (7/7 tasks executed on `chore/sprint-24-engineering-audit`)**:
  - **Task 24.3 (`#61`)**: Fixed `((elapsed++))` under `set -euo pipefail` in `scripts/edutrack.sh`, added PID/PGID/start-time ownership verification to prevent accidental termination of unrelated processes, added external occupied-port owner diagnostics, and created `scripts/test-edutrack.sh`.
  - **Task 24.1 (`#59`)**: Standardized `.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` across all remaining 5 domain services (`identity`, `student`, `classroom`, `activity`, `notification`), removed obsolete pre-JWT `teste-e2e.sh`, archived `testes.md` to `docs/labs/api-and-sql-lab.md`, and updated `docs/technical-debt-register.md`.
  - **Task 24.4 (`#62`)**: Added deterministic SHA-256 `package-lock.json` sync (`./scripts/edutrack.sh sync-deps` + `node_modules/.edutrack-lock.sha256`), expanded `scripts/test-edutrack.sh` to **7/7 passing**, verified `frontend` (`eslint` + **35/35** + Vite build) and `mobile` (`expo lint` 0 errors + **13/13**).
  - **Task 24.5 (`#63`)**: Configured `.github/dependabot.yml` across all 7 Maven services, `frontend`, `mobile`, and GitHub Actions; documented prod vs dev npm/Maven audit baseline in `docs/dependency-health.md` (without running `npm audit fix --force`).
  - **Task 24.6 (`#64`)**: Hardened `.github/workflows/ci.yml` with `concurrency`, `max-parallel: 4`, bounded exponential retry strictly on Maven dependency resolution (`HTTP 429`), unretried deterministic `test`, `mobile` lint, ShellCheck, and `./scripts/test-edutrack.sh`.
  - **Task 24.2 (`#60`)**: Replaced 10 machine-specific `file://` links inside `docs/` with relative paths (**0 broken local links across 51 Markdown files**) and linked Epic `#138` in `docs/roadmap-cycle-2.md`.
  - **Task 24.7 (`#65`)**: Created `CHANGELOG.md`, `docs/release-checklist.md` (reproducible demo playbook + `v0.9.0-beta` gate without auto-publishing tag), and updated GitHub repository About description and topics.

---

## 2026-12-31 — Sprint 25: Identity, Security & Privacy (`#46`, `#66`–`#71`)

- **Escopo entregue em `feat/sprint-25-identity-security-privacy` (6 commits incrementais, 1 por task)**:
  - **Task 25.4 (`#69`)**: Perfis `application-staging.properties` e `application-prod.properties` nos 7 serviços (`show-sql=false`, segredos externalizados, CORS configurável, HSTS em `prod`), guardião fail-fast `ProductionSecurityProfileGuard` no `identity-service` + `ProdContextNoDemoSeedTest` (`0` contas demo em `prod`), e remoção de credenciais demo em bundles de produção (`VITE_ENABLE_DEMO_ACCOUNTS=false npm run build` com `0` ocorrências de `Manager123!`/`Teacher123!` em `frontend/dist`).
  - **Task 25.1 (`#66`)**: Ciclo completo de conta no `identity-service` (`AccountToken` armazenado apenas com `SHA-256`, `PasswordPolicyValidator`, `AccountTokenDeliveryPort` plugável sem logar tokens brutos): `POST /auth/users/invite`, `POST /auth/activate`, `POST /auth/password/change`, `POST /auth/password/forgot` (`202` anti-enumeração) e `POST /auth/password/reset` (`410 Gone` em token expirado, `400` em replay, `401` em conta desativada).
  - **Task 25.2 (`#67`)**: Sessões rotativas (`RefreshSession`), `POST /auth/refresh` com detecção de reuso revogando a família inteira (`401`), `POST /auth/logout`, `POST /auth/logout-all`, invalidação imediata por `tokensValidAfter`/desativação em `JwtAuthenticationFilter`, suporte a `refreshToken` + limpeza total no `frontend` em modo computador compartilhado (**36/36** testes Web), e [ADR 0003](adr/0003-session-and-revocation-strategy.md).
  - **Task 25.3 (`#68`)**: Matriz RBAC completa de todos os 6 serviços atualizada em `docs/identity-and-access.md`, claim opcional `schoolCode` emitido/verificado em `JwtTokenService`, [ADR 0004](adr/0004-multi-school-isolation.md) para isolamento multi-escola, e validação das 6 suítes de segurança RBAC.
  - **Task 25.5 (`#70`)**: Inventário LGPD coluna-a-coluna nos 6 bancos + regras de retenção/anonimização + separação explícita entre salvaguardas técnicas e revisão jurídica/DPO em `docs/privacy-roadmap.md`, mais `PiiRedactor` e `PiiRedactorAndLogSafetyTest` (Logback `ListAppender` garantindo zero vazamento de token bruto/CPF/senha em logs).
  - **Task 25.6 (`#71`)**: Criado `SECURITY.md` na raiz do repositório, implementado bloqueio defensivo temporário após 5 falhas consecutivas de login (`429 Too Many Requests` + `Retry-After`) e logs estruturados `[SECURITY_AUDIT]` com e-mail mascarado e zero senhas/tokens, validado por `LoginLockoutAndAuditIntegrationTest` e scan confirmando `0` arquivos `.env`/chaves privadas rastreados no Git.

---

## 2027-01-01 — Sprint 29: Quality Engineering & Performance (`#50`, `#91`–`#97`)

- **Escopo concluído em `feat/sprint-29-quality-performance` (combinando `#92` e `#96` já entregues no PR `#181` com 5 commits incrementais)**:
  - **Task 29.3 (`#93`, `cf3d7ef`)**: Configurado `jacoco-maven-plugin` `0.8.12` nos 7 serviços Java (`./mvnw test jacoco:report`); registradas coberturas reais por serviço (`identity` 88.8%/69.0%, `student` 85.9%/52.1%, `classroom` 84.9%/52.7%, `activity` 88.5%/63.1%, `grade` 83.1%/63.6%, `notification` 76.4%/53.8%, `api-gateway` 89.6%/45.8%), metas não-vaidosas para motores críticos (`GradeCalculationEngine` 98.8%/84.6%, `LearningAnalyticsEngine` 97.8%/86.9%, políticas de acesso), e avaliação de SpotBugs/Checkstyle em `docs/quality-engineering-roadmap.md`.
  - **Task 29.1 (`#91`, `239e487`)**: Perfil Maven dedicado `-Pintegration-tc` (`maven-failsafe-plugin` rodando `**/*TCIT.java`) mantendo `./mvnw test` rápido em H2 intacto; 7/7 testes reais com Testcontainers PostgreSQL 16 + RabbitMQ 3 aprovados localmente (`IdentityPostgresTCIT`, `StudentPostgresTCIT`, `ClassroomPostgresTCIT`, `ActivityPostgresTCIT`, `GradePostgresTCIT`, `NotificationPostgresAndRabbitMqTCIT` validando consumo `grade.published`, idempotência por `eventId` e roteamento de poison message para `edutrack.notifications.dlq`), mais job paralelo `testcontainers-integration` em `.github/workflows/ci.yml`.
  - **Task 29.4 (`#94`, `8ef508e`)**: Snapshots OpenAPI 3.1.0 dos 6 serviços de domínio (`docs/contracts/openapi/*.json`: 92 rotas, 99 schemas DTO), `OpenApiContractExportTest` em cada serviço, validador + detector de breaking changes `scripts/check-openapi-contracts.py`, testes negativos `scripts/test-openapi-contracts.py` (3/3), avaliação OpenAPI diff vs Spring Cloud Contract vs Pact, e gate em `.github/workflows/ci.yml`.
  - **Task 29.5 (`#95`, `c3b6213`)**: Suíte `perf/edutrack-load.js` + `perf/README.md` com trava de segurança localhost-only cobrindo os 6 cenários críticos; executada via `grafana/k6:latest` contra a pilha local isolada (`3.797` requisições em `42,3s`, `89,74 req/s`, `p50=16,49ms`, `p95=102,32ms`, `p99=252,92ms`, taxa de erro HTTP `0,05%`, RSS combinada `~1,48 GB` nos 7 JVMs, identificando BCrypt CPU-bound e corrida de primeiro insert em `PUT /attendance/assignments/{id}/daily`).
  - **Task 29.7 (`#97`, `14835ef`)**: Corrigidos `KeyboardAvoidingView` (`LoginScreen.js`, `TeacherGradesScreen.js`) e borda `"bottom"` do `SafeAreaView` (`App.js`), `expo lint` (0 erros) + **14/14** testes mobile + bundle web de produção sem credenciais demo; matriz honesta de diferenças Expo Web vs nativo e checklist de dispositivo físico Android em `docs/boletim-plus-mobile.md` §4 (registrando explicitamente 0 dispositivos Android conectados via `adb` e indisponibilidade de macOS/iOS no host Linux).

---

## 2027-01-01 — Sprint 30: Human-Computer Interaction, Web UX & Orbit Design System (`#51`, `#98`, `#101`, `#102`, `#182`, `#183`, `#184`)

- **Escopo concluído em `feat/sprint-30-hci-web-ux-orbit` (6 commits incrementais, preservando honestamente abertas as sessões empíricas com humanos `#99`, `#100`, `#103`)**:
  - **Task 30.4 (`#101`, `daaac0d`, `cc33e03`)**: Consolidação 1-para-1 dos tokens EduTrack Orbit (Space Grotesk, DM Sans, cobalto `#214CDB`, menta `#65E4BF`, âmbar `#FFBE50`, superfícies, espaçamentos, raios e estados interativos/acessíveis) entre `frontend/src/Orbit.css` e `mobile/src/theme/tokens.js` + `EmptyState` em `UiPrimitives.js`, com verificação automática de sincronia em `mobile/tests/accessibility.test.mjs` (**15/15** testes mobile + `expo lint` limpos) e especificação completa das 15 categorias em `docs/orbit.md`.
  - **Issue `#182` (`bbbc5d5`)**: Planilha anual de 4 bimestres (`ClassGradeGrid.jsx` + `gradeSpreadsheet.js` + `ClassGradeGrid.css`): colunas `Estudante | 1º bim. | 2º bim. | 3º bim. | 4º bim. | Média anual | Recuperação | Média final` adaptáveis à estrutura letiva, affordance de edição visível antes do hover (`✎`), nome + matrícula fixos com desambiguação de homônimos, destaque de linha/coluna, navegação por teclado (`Enter`/`Setas`/`Esc`), estado anual `Pendente` sem inventar média parcial (`#115`/`#107`), e E2E Playwright + `axe-core` com 30 estudantes sintéticos em `320px`/`720px`/`1440px`.
  - **Issue `#183` (`fb4099f`)**: Calendário escolar mensal semântico (`CalendarPage.jsx` + `calendarMonth.js` + `CalendarPage.css`): tabela mensal `<table>` + `<caption>` + 7 `<th scope="col">` como visualização padrão, meses de 6 linhas (agosto/2026) e bissextos (fev/2028) sem deslocamento UTC, legenda com palavras + símbolos distinguindo ausência de dados de feriado, detalhamento de sábado letivo (`Sábado letivo · horário de segunda-feira`), painel acessível com retorno de foco ao pressionar `Esc`, alternância `Mês / Lista` preservando filtros, e formulários da direção ocultos atrás de botão explícito. Descoberta e correção real de WCAG 2.5.3 (`label-content-name-mismatch`) substituindo `aria-label` divergente por `.sr-only` dentro dos botões de dia.
  - **Issue `#184` (`58de704`)**: Boletim escolar unificado tela + impressão A4 (`SchoolReportCard.jsx` + `SchoolReportCard.css` + `reportCardDocument.js`) compartilhado entre `Portal.jsx` (Estudante e Responsável) e `GradebookPage.jsx` (Direção/Docente): cabeçalho completo (escola, estudante, matrícula, turma, turno, ano letivo, data de publicação), ordem exata de colunas, preservação da ação secundária *"Como minha média foi calculada?"*, exclusão de controles operacionais/auditoria na impressão (`.no-print` + `@media print` A4 com repetição de `thead`, `padding-left: 0` no layout gerencial e aviso não-oficial `#143`), isolamento estrito `publishedOnly` + `studentId` e correção de overflow em `720px` via `min-width: 0` no grid CSS. Validado por **44/44** testes unitários Web + E2E comparando tela, prévia A4 e PDF real gerado no Chromium (incluindo boletim multipágina com 18 disciplinas).
  - **Task 30.1 (`#98`, `4da7518`)**: Protocolo completo de pesquisa ética em `docs/usability-research-plan.md` (critérios para 5 docentes, 2 gestores e famílias/estudantes com consentimento do responsável legal sob LGPD Art. 14, roteiros neutros sem pistas de interface, dataset sintético e proibição explícita de fabricar dados) + agregador Brooke (1996) SUS `scripts/sus_report.py` com trava `N = 0` e bloqueio de PII.
  - **Task 30.5 (`#102`, `e7f2401`)**: Matriz de paridade Figma (`efHN7QRm0pOxsoJZnoC5vr`) vs implementação em `docs/orbit.md`, captura reproduzível dos 4 novos PNGs sintéticos em `screenshot/orbit/sprint30-*.png` (0 links quebrados) e inclusão das 3 novas suítes Playwright + `sus_report.py --self-test` em `.github/workflows/ci.yml`.
- **Pendência humana preservada honestamente**: `#99` (usabilidade docente), `#100` (usabilidade estudante/responsável) e `#103` (síntese empírica & SUS) permanecem abertas (`N = 0` sessões humanas conduzidas até o momento) aguardando execução moderada pelo proprietário do projeto.

---

## 2027-01-01 — Sprint 28: Data Reliability & Disaster Recovery (`#49`, `#85`–`#90`)

- **Escopo concluído em `feat/sprint-28-data-reliability-dr` (4 commits incrementais, 100% validado contra PostgreSQL 16 + RabbitMQ 3 reais)**:
  - **Task 28.1 (`#85`, `3c1cf3b`)**: [ADR 0005](adr/0005-database-migrations-flyway.md) escolhendo **Flyway** sobre Liquibase; criadas migrações `V1__baseline.sql` nos 6 bancos de domínio (`identity_db`, `student_db`, `classroom_db`, `activity_db`, `grade_db`, `notification_db`), troca global de `spring.jpa.hibernate.ddl-auto=update` para `validate` em runtime PostgreSQL com `baseline-on-migrate=true` (`baseline-version=1`), e validação integral de todas as 24 entidades nos 6 serviços contra PostgreSQL 16 + `FlywayBaselineUpgradeTCIT` (preservando linhas pré-existentes de bases legadas do Hibernate).
  - **Tasks 28.2–28.4 (`#86`, `#87`, `#88`, `f676d6e`)**: Criado pipeline de backup criptografado `scripts/backup-postgres.sh` (custom dump PG 16 com fallback automático em container quando o `pg_dump` do host é `< 16`, criptografia AES-256-CBC + PBKDF2 200k iterações, `SHA256SUMS`, retenção, zero segredos em log e alerta JSON `BACKUP_ALERT`), drill descartável `scripts/restore-drill.sh --disposable` (proíbe execução sem flag explícita, restaura os 6 bancos em ordem canônica e valida órfãos cross-service) e plano de DR completo em `docs/disaster-recovery-plan.md`. Drill real via `scripts/test-dr-pipeline.sh`: **backup em 2s**, **restore completo dos 6 bancos em 6s** com 100% de integridade nas 11 tabelas e 0 órfãos.
  - **Task 28.5 (`#89`)**: [ADR 0006](adr/0006-transactional-outbox-pattern.md) analisando dual-write e Polling Outbox vs CDC; implementada tabela `outbox_events` (`V2__outbox_events.sql`), escrita atômica na mesma `@Transactional` em `GradeEventPublisher`, worker `OutboxRelayWorker` com backoff exponencial + limpeza de retenção (7 dias) + feature flag de rollback, validados contra PostgreSQL 16 + RabbitMQ 3 em `GradeOutboxRelayTCIT`.
  - **Task 28.6 (`#90`)**: Testes de concorrência real no PostgreSQL 16 adicionados em `ClassroomPostgresTCIT` (capacidade exata sem overbooking com 5 estudantes disputando 2 vagas, prevenção de sessões duplicadas de frequência sob 4 `PUT /daily` simultâneos e bloqueio de mutações em período encerrado), somados ao verificador estritamente somente leitura `scripts/reconcile-academic-data.sh` (testado para 0 anomalias e detecção positiva de matrícula órfã `student_id=99999`).

---

## 2027-01-01 — Sprint 26: Cloud Deployment, Infrastructure as Code & FinOps (`#47`, `#72`–`#77`)

- **Escopo concluído em `feat/sprint-26-cloud-iac-hardening` (respeitando estritamente o guardrail de zero provisionamento pago automático)**:
  - **Task 26.1 (`#72`)**: [ADR 0007](adr/0007-cloud-deployment-architecture.md) comparando EC2 `t3.medium` + Docker Compose (PostgreSQL 16 consolidado hospedando os 6 bancos lógicos isolados) vs ECS Fargate/RDS vs EKS, dimensionado pela RSS real medida na Sprint 29 (`~1,48 GB` nos 7 JVMs), com teto de **≤ USD 35/mês** (~USD 20/mês com agendamento 12h/dia) e teardown em comando único.
  - **Tasks 26.2 & 26.6 (`#73`, `#77`)**: Criada base modular em `infra/terraform/` (`network`, `compute`, `finops`) com Security Group mínimo (`80`/`443` apenas; rejeição de SSH `0.0.0.0/0`; DB e RabbitMQ privados), IMDSv2 obrigatório, EBS `gp3` criptografado, IAM mínimo (SSM + S3 backups), alertas AWS Budgets em **50%/80%/100%**, agendamento opcional fora de expediente via EventBridge Scheduler e validação offline `terraform fmt -check -recursive && terraform validate` (0 erros, 0 avisos) integrada à CI.
  - **Task 26.3 (`#74`)**: Todos os 7 Dockerfiles Java endurecidos com `JAVA_OPTS="-XX:MaxRAMPercentage=65.0 -XX:InitialRAMPercentage=30.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"` e `HEALTHCHECK`; `frontend/Dockerfile` com `HEALTHCHECK` e `VITE_DEMO_BANNER`; `docker-compose.full.yml` atualizado com `mem_limit`, `cpus`, `condition: service_healthy` e rotação `json-file` (`10m × 3`).
  - **Task 26.4 (`#75`)**: Criados `docker-compose.demo.yml`, `deploy/postgres/init-six-databases.sql`, proxy reverso endurecido `deploy/nginx/edutrack-demo-https.conf` (TLS 1.2/1.3, `http2 on`, HSTS, rate limiting por IP e bloqueio `403` em `/swagger-ui`, `/v3/api-docs`, `/rabbitmq`, `/actuator`, validado com `nginx -t`), script idempotente `scripts/reset-demo-environment.sh` e banner sintético opt-in `VITE_DEMO_BANNER` em `frontend/src/App.jsx`. A ativação ao vivo de `demo.edutrack.telicooliveira.com.br` (AWS + DNS + Certbot) permanece aberta aguardando aprovação financeira do proprietário.
  - **Task 26.5 (`#76`)**: Criado `.github/workflows/cd.yml` publicando imagens imutáveis (`sha-<shortsha>` e SemVer) no GHCR, com gate pós-deploy `/gateway/health` + rollback automático em `staging` e promoção manual aprovada em `production`.

---

## 2027-01-02 — Sprint 27: Observability, Monitoring & Site Reliability Engineering (`#48`, `#78`–`#84`)

- **Escopo concluído em `feat/sprint-27-observability-sre` (7 commits incrementais, zero PII em telemetria e exposição estritamente interna)**:
  - **Task 27.1 (`#78`, `926dfe4`)**: Adicionado `spring-boot-starter-actuator` nos 6 microsserviços de domínio (somando-se ao `api-gateway`), configurados grupos `liveness` (`livenessState`) e `readiness` (`readinessState,db` + `rabbit` nos 4 serviços com mensageria), `show-details=never`, regras restritivas em `SecurityConfig`, `HEALTHCHECK` atualizado para `/actuator/health/readiness` nos 7 Dockerfiles Java e polling de readiness em `scripts/edutrack.sh`, validado por 21 testes automatizados (`ActuatorHealthProbesTest` / `GatewayActuatorProbesTest`).
  - **Task 27.2 (`#79`, `4fc3c89`)**: Adicionado `micrometer-registry-prometheus` e histogramas HTTP (`percentiles-histogram.http.server.requests=true`) nos 7 serviços, bloqueio explícito `403` de `/actuator` em `deploy/nginx/edutrack-https.conf`, `observability/prometheus/prometheus.yml` e contadores de negócio sem identificadores pessoais (`edutrack_auth_logins_total`, `edutrack_grades_submitted_total`, `edutrack_attendance_saved_total`, `edutrack_outbox_relayed_total`, `edutrack_notifications_processed_total`, `edutrack_notifications_failed_total`) com testes automatizados comprovando ausência de labels PII (`studentId`, `email`, `cpf`, `password`).
  - **Task 27.3 (`#80`, `ce73fdc`)**: Criados 7 dashboards Grafana JSON versionados sob `observability/grafana/dashboards/` (`01` Platform Overview até `07` Academic Workflow Performance), provisionamento automático de datasources (Prometheus, Loki, Tempo) e dashboards, overlay opcional `docker-compose.observability.yml` (portas vinculadas exclusivamente a `127.0.0.1`) e validador automatizado `scripts/validate-observability.py`.
  - **Task 27.4 (`#81`, `f2d64a1`)**: Implementado `StructuredJsonLogLayout` (JSON em linha única sem dependências extras pesadas, com redação determinística de CPF formatado/11 dígitos, Bearer/JWT, e-mails e `password`/`secret`), `logback-spring.xml` com rollback instantâneo via profile `plain-logs`, `CorrelationIdFilter` + `RestClientCustomizer` + encaminhamento `X-Correlation-Id` no `api-gateway`, e configurações Loki (retenção de 14 dias) + Promtail, validados em todos os 7 serviços.
  - **Task 27.5 (`#82`, `16cfa20`)**: Instrumentados `micrometer-tracing-bridge-otel` + `opentelemetry-exporter-otlp` nos 7 serviços com propagação W3C `traceparent` (Gateway -> `RestClient` -> RabbitMQ via `spring.rabbitmq.*.observation-enabled=true`), amostragem configurável por `OTEL_TRACES_SAMPLER_ARG` (`1.0` local / `0.1` produção), `observability/tempo/tempo-config.yml` e testes de propagação ponta a ponta (`DistributedTracingPropagationTest`).
  - **Task 27.6 (`#83`, `aee974d`)**: Publicados `docs/sre-slos-and-error-budgets.md` e `docs/observability-roadmap.md` mapeando cada SLI PromQL às métricas reais da Task 27.2, separando explicitamente a linha de base medida no k6 (`#95`) dos alvos propostos para piloto (99,5%) e produção (99,9%), política de burn-rate de error budget e protocolo de ratificação pós-piloto.
  - **Task 27.7 (`#84`, `8a143ba`)**: Criados `observability/prometheus/alerts.yml` (10 regras com cláusulas `for:` e severidades `SEV1`–`SEV2`), `observability/alertmanager/alertmanager.yml`, 4 runbooks operacionais + matriz `SEV1`–`SEV4` (`docs/runbooks/`), template blameless e estudo de caso real do incidente Maven Central HTTP 429 (`docs/postmortems/2026-12-maven-central-http-429.md`), script de exercício isolado `scripts/sre-incident-drill.sh` e validação automática `promtool check rules` / `promtool check config` na CI.

---

## 2027-01-02 — Sprint 31: Internationalization & Localization (`#52`, `#104`–`#108`)

- **Escopo concluído em `feat/sprint-31-i18n-l10n` (5 commits incrementais, Web + Mobile + `grade-service`)**:
  - **Task 31.1 (`#104`, `f284489`)**: [ADR 0008](adr/0008-internationalization-architecture.md) selecionando motor leve nativo `Intl` + React Context sem dependências externas (compatível com React 19.2/19.3, Vite 8, Expo 58/RN 0.88 e `node --test`), convenções de namespaces, fallback `en-US`, modo `x-pseudo` e guarda de dispositivo compartilhado.
  - **Task 31.2 (`#105`, `8007ae5`)**: Catálogos completos `pt-BR`, `en-US` e `es` em `frontend/src/i18n/locales/` e `mobile/src/i18n/locales/`, `I18nProvider` atualizando `<html lang>` e seletores acessíveis (`LanguageSwitcher.jsx` e `BoletimHeader.js`).
  - **Task 31.3 (`#106`, `681aeb3`)**: Formatadores regionais centralizados (`formatters.js` em Web e Mobile) com datas sem deslocamento UTC, fuso IANA explícito, decimais/percentuais, `Intl.PluralRules`, parsing `,`/`.` distinguindo `null` de `0`, e glossários escolares/calendário preservando contratos REST ISO-8601.
  - **Task 31.4 (`#107`, `7c0e63f`)**: Migração Flyway `V3__grading_policy_scale.sql`, `ScaleMode` (`POINTS` / `PERCENTAGE`) e `maxScore` em `GradingPolicy` / `GradeCalculationEngine` com normalização `0–100%`, validação de escalas `0–10` / `0–15` / `0–100%` e preservação imutável de `policyVersion` histórico (0 quebras no contrato OpenAPI).
  - **Task 31.5 (`#108`)**: Gate de CI `scripts/check-i18n-parity.mjs` (100% de paridade de chaves e `{{placeholders}}`), mapeamento de códigos de erro estruturados do backend (`errorMapper.js`) e teste Playwright `frontend/tests/sprint31-i18n.e2e.js` validando troca ao vivo, ARIA e 0 overflow em `360px` nos 3 idiomas + `x-pseudo`.

---

## 2027-01-02 — Sprint 32: Boletim+ Offline-First Experience (`#53`, `#109`–`#114`)

- **Escopo concluído em `feat/sprint-32-offline-first-mobile` (6 commits incrementais, zero sobrescrita silenciosa e minimização estrita LGPD)**:
  - **Task 32.1 (`#109`, `6e87b02`)**: [ADR 0009](adr/0009-boletim-plus-offline-first.md) definindo adaptador plugável de armazenamento offline, minimização estrita (`studentId`, `name`, `registration` — zero CPF/endereço/telefone/responsável), TTL 24h/72h de cache vs durabilidade da fila de mutações, isolamento por `userId` e proibição de sobrescrita silenciosa em conflitos.
  - **Task 32.2 (`#110`, `32d161c`)**: `mobile/src/offline/storageAdapter.js`, `classroomCache.js` e indicador explícito de **Offline mode** + **Last synced** em `TeacherClassesScreen.js` (validado em `offlineCache.test.mjs`).
  - **Task 32.3 (`#111`, `2acc84d`)**: Fila idempotente de frequência diária (`attendanceQueue.js`, estado inicial `UNRECORDED`), tela `TeacherAttendanceScreen.js` e endpoints `getDailyAttendance`/`saveDailyAttendance` em `boletimApi.js`.
  - **Task 32.4 (`#112`, `52f10fc`)**: Rascunhos persistentes de notas (`gradeDraftQueue.js`, distinguindo `null`, `0,00` e `excused`, reconciliação HTTP `207` e confirmação explícita online para publicação) integrados em `TeacherGradesScreen.js`.
  - **Task 32.5 (`#113`, `be5e542`)**: Motor unificado `syncEngine.js` (backoff exponencial limitado, `409 Conflict` com `SyncConflictCard.js`, pausa/retomada `401` para mesmo usuário, parada limpa `403`) e limpeza síncrona no logout e troca de conta em `AuthContext.js`.
  - **Task 32.6 (`#114`)**: Matriz automatizada dos 7 cenários de disrupção em `mobile/tests/offlineResilience.test.mjs` (modo avião, Wi-Fi instável, interrupção `207`, restart do app, reboot + TTL, edição concorrente Web+Mobile `409`, atribuição revogada `403` + `401` + wipe de conta). Ressalva honesta: teste complementar em aparelho físico Android/iOS acompanha `#97`.

---

## 2027-01-02 — Sprint 33: Academic Documents & School Operations (`#54`, `#115`–`#119`)

- **Escopo concluído em `feat/sprint-33-academic-documents-operations` (5 commits funcionais + 1 commit de documentação)**:
  - **Task 33.1 (`#115`, `22db8ce`)**: Consolidação acadêmica anual (`GET /report-cards/student/{studentId}/yearly`) em `grade-service` agregando múltiplos períodos preservando `policyVersion` e `classroomId` originais por período, detectando transferências no meio do ano sem duplicação e marcando anos incompletos como `PARTIAL` sem inventar média anual (`YearlyConsolidationIntegrationTest`).
  - **Task 33.2 (`#116`, `02d920a`)**: Expansão do catálogo de relatórios escolares minimizados LGPD: exportações CSV/HTML de boletim individual e relatório operacional de turma (desempenho, fila de recuperação e notas pendentes/rascunho) em `grade-service`, e relatório de carga docente + fechamento de diários (`GET /reports/workload` e `/export`) em `classroom-service`, reutilizando escape de formula injection e HTML semântico com RBAC rigoroso (`GradeReportsExportIntegrationTest`, `WorkloadReportIntegrationTest`).
  - **Task 33.3 (`#117`, `0827d13`)**: [ADR 0010](adr/0010-accessible-pdf-generation.md) avaliando Headless Chromium, OpenHTMLtoPDF, PDFBox e renderizador PDF 1.4 puro em Java (`InstitutionalPdfRenderer`, 0 dependências externas e `< 2 MB` de heap), habilitado via `?format=pdf` (`application/pdf`) em boletins e diários com texto selecionável, `/Title`, `/Lang`, `/DisplayDocTitle`, branding escolar, paginação `Page X of Y`, versão `EduTrack Template v1.0` e aviso explícito não-oficial.
  - **Task 33.4 (`#118`, `bf5deda`)**: Importação transacional CSV com prévia dry-run (`POST /students/import/preview`, `POST /students/import/apply`), trilha de auditoria imutável (`V2__import_audit_logs.sql`, `GET /students/import/audit`), limites de tamanho/linhas, neutralização de fórmulas e exportação autorizada minimizada (`GET /students/export` sem CPF) restritos a `MANAGER` em `student-service` (`StudentCsvImportIntegrationTest`).
  - **Task 33.5 (`#119`, `8e7d460`)**: Comunicados institucionais com escopo (`POST /notifications/announcements` `SCHOOL_ALL` e `CLASSROOM_SCOPE`, restrito a `MANAGER`), exclusão estrita de responsáveis revogados (0 dependentes ativos), recibo de leitura (`readAt`), preferências de entrega (`V2__announcements_and_preferences.sql`, `GET/PUT /notifications/preferences` com `emailOptIn`/`pushOptIn` opt-in `false` por padrão) e avaliação de canais e-mail/push + LGPD sem provisionamento pago em `docs/messaging-and-notifications.md` e `docs/privacy-roadmap.md` (`AnnouncementAndPreferenceIntegrationTest`).

---

## 2027-01-02 — Sprint 34: Controlled Educational Pilot Readiness (`#55`, `#120`–`#124`)

- **Escopo concluído em `feat/sprint-34-controlled-educational-pilot` (5 commits incrementais, cada um enviado ao remote)**:
  - **Task 34.1 (`#120`, `d4271c7`)**: Carta de governança do piloto (`docs/pilot-governance-charter.md`) com pré-requisitos Go/No-Go objetivos, critérios de seleção de escola, salvaguardas LGPD, SLAs ligados aos runbooks da Sprint 27, critérios de abortagem automática e saída segura com exportação integral + certificado de exclusão.
  - **Task 34.2 (`#121`, `f3924e1`)**: Perfil `--profile pilot` em `scripts/seed-demo-data.py` gerando 1 escola sintética (`EM-PILOT-01`), 5 professores, 4 turmas, 5 disciplinas, 4 bimestres, **104 estudantes sintéticos**, 35 responsáveis (incluindo vínculo revogado), notas publicadas/rascunho/zero/justificadas/recuperação e frequência com alertas `< 75%`, comprovado 100% idempotente em dupla execução por `scripts/test-seed-pilot.py`.
  - **Task 34.3 (`#122`, `3d17b76`)**: Playbook de onboarding e simulação guiada (`docs/pilot-execution-playbook.md`) cobrindo diretor, professor e responsável com formulários sem PII e registro de incidentes ligado aos níveis `SEV1`–`SEV4`.
  - **Task 34.4 (`#123`, `092409d`)**: Rubrica de comparação de linha de base (`docs/pilot-validation-case-study.md`) e agregador `scripts/pilot_metrics_report.py` com trava contra fabricação `N = 0` e bloqueio de PII.
  - **Task 34.5 (`#124`)**: Avaliação de prontidão e notas de release `v1.0.0-rc.1` (`docs/releases/v1.0.0-rc.1-readiness.md`) sem criar a tag Git antes da aprovação formal do proprietário.

---

## 2027-01-02 — Sprint 35: Applied Artificial Intelligence for Education (`#56`, `#125`–`#129`)

- **Escopo concluído em `feat/sprint-35-pedagogical-ai-exploration` (5 commits incrementais, zero provisionamento pago de LLM e `app.ai.enabled=false` por padrão)**:
  - **Task 35.1 (`#125`, `f2fbcc5`)**: [ADR 0011](adr/0011-applied-educational-ai-governance.md) reconciliando formalmente o adiamento da Sprint 14 (`#11` / ADR 0002) com fronteiras independentes de provedor, firewall zero-PII sob LGPD Art. 14, teto de custo, escritas exclusivamente humanas e kill-switch.
  - **Task 35.2 (`#126`, `7d7bc76`)**: Avaliação de 5 fluxos de assistente docente BNCC zero-PII em `docs/ai-teacher-assistant-evaluation.md` comparando templates determinísticos vs rascunhos sugeridos opt-in.
  - **Task 35.3 (`#127`, `1c175e3`)**: Avaliador determinístico explicável `ExplainableEarlyWarningEvaluator` + `ExplainableEarlyWarningEvaluatorTest` no `grade-service` (100% lastreado no banco, excluindo `DRAFT` e `excused`, `automatedDecisionAllowed=false`) e protocolo de auditoria de falsos positivos em `docs/learning-analytics.md`.
  - **Task 35.4 (`#128`, `4757de6`)**: Avaliação técnica de correção assistida OMR/OCR/rubricas em `docs/ai-assisted-correction-evaluation.md` com `imageRetention=0`, destaque obrigatório de ambiguidades e gravação estrita como `DRAFT` com atribuição no `GradeHistory`.
  - **Task 35.5 (`#129`)**: Harness determinístico `scripts/ai_safety_eval_harness.py` e gates quantitativos em `docs/ai-safety-and-killswitch-evaluation.md` (firewall PII, allowlist BNCC, teto de custo e paridade com kill-switch desligado).

---

## 2027-01-02 — Épico #138: Education Network Management & Public-Sector Capabilities (`#139`–`#148`)

- **Escopo concluído em `feat/epic-138-education-network-capabilities` (10 commits incrementais enviados ao remote após cada entrega)**:
  - **#139 (`f6970dc`)**: Perfil `--profile network` em `scripts/seed-demo-data.py` gerando 3 escolas sintéticas (`EM-NORTE-01`, `EM-SUL-02`, `EM-CENTRO-03`) e contas por papel (secretaria, direção, docentes, responsáveis), comprovado 100% idempotente em `scripts/test-seed-pilot.py`. *(Instância HTTPS hospedada em nuvem segue aguardando aprovação financeira do proprietário conforme `#75`.)*
  - **#140 (`8707d71`)**: Trilha de auditoria imutável (`V3__data_access_audit_logs.sql`, `GET /students/audit-logs`), exportação de portabilidade LGPD Art. 18 (`GET /students/{id}/lgpd/export`) e anonimização de saída em duas etapas preservando integridade estatutária (`POST /students/{id}/lgpd/anonymize`) em `student-service`.
  - **#141 (`002705b`)**: Mapeamento INEP Educacenso `2026-v1` (`docs/educacenso-inep-mapping.md`), validador estrutural e gerador pipe-delimited (`00`–`60`) em `GET /reports/educacenso/validate` e `/export` (`classroom-service`).
  - **#142 (`df55907`)**: Pré-matrícula online com protocolo e fila de espera (`V2__pre_enrollments.sql`), alocação atômica sob `PESSIMISTIC_WRITE`, controle de vagas por escola/turma, rematrícula em lote dry-run/apply e transferência entre escolas preservando histórico (`POST /enrollments/{id}/network-transfer`) em `classroom-service`.
  - **#143 (`b9b4421`)**: Emissão dos 6 documentos escolares (`TRANSCRIPT`, 4 declarações e `FINAL_MINUTES`) em PDF/UA-1 estruturado (`/StructTreeRoot`, `/Lang`, `/DisplayDocTitle`) com código verificador SHA-256 (`V4__issued_school_documents.sql`) e endpoint público minimizado `GET /report-cards/documents/verify/{code}` sem PII/CPF/rascunhos em `grade-service`.
  - **#144 (`40b6159`)**: Modalidades `EARLY_CHILDHOOD`/`ELEMENTARY`/`HIGH_SCHOOL`/`EJA`, trava não-numérica LDB para Educação Infantil, pareceres descritivos pelos 5 Campos de Experiência BNCC (`V3__modalities_and_descriptive_reports.sql`, `/reports/descriptive`) e etapas/segmentos EJA em `classroom-service`.
  - **#145 (`32301ee`)**: Diagnósticos BNCC não-somativos, mapas de habilidades por turma/estudante e trilhas de reforço (`V5__bncc_diagnostics_and_reinforcement.sql`, `/analytics/bncc-diagnostics` e `/analytics/reinforcement-tracks`) em `grade-service` 100% isolados de notas somativas.
  - **#146 (`181c0a2`)**: [ADR 0012](adr/0012-school-transport-attendance-integration.md), sincronização minimizada de transporte escolar e eventos de embarque idempotentes (`V4__school_transport_sync.sql`), alertas de discrepância (`BOARDED_WITHOUT_ATTENDANCE`, `ATTENDED_WITHOUT_BOARDING`, `TRANSPORT_FAILURE_ABSENCE`) e painel por rota (`/attendance/transport/**`) em `classroom-service`.
  - **#147 (`71725e9`)**: Consumo do evento `attendance.absent` no `notification-service` respeitando revogação imediata de responsáveis e nova tela acessível `FamilyCommunicationsScreen.js` (comunicados, alertas de falta/nota com recibo de leitura e agenda do calendário escolar) no Boletim+ Mobile (`mobile/tests/familyCommunication.test.mjs`).
  - **#148**: Painel gerencial da rede de ensino (`GET /reports/network/overview`, `/dropout-alerts` com fronteira exata `74,99% < 75,00%` da LDB Art. 24 e `/export?format=csv|html` agregado sem PII individual) em `classroom-service`.

---

## 2027-01-02 — Épico #57: Developer Portfolio & Engineering Evidence (`#130`–`#134`)

- **Escopo concluído em `docs/epic-57-developer-portfolio` (commits incrementais com verificação automatizada de links e caminhos)**:
  - **#130**: Reestruturação executiva do `README.md` (badge real de CI, stack, arquitetura, galerias Orbit/Boletim+, perfis sintéticos `demo`/`pilot`/`network`, ADRs `0001`–`0012` e seção honesta de pendências abertas), conciliação de `docs/roadmap-cycle-2.md` e auditor automatizado `scripts/verify-portfolio-links.py`.
  - **#132**: Estudo de caso arquitetural em `docs/architecture-case-study.md` comparando os 7 microsserviços do EduTrack contra um Monólito Modular (Spring Modulith), analisando propriedade de dados, consistência distribuída (lock pessimista, `@Version`, `Idempotency-Key`, `207 Multi-Status`, Transactional Outbox), custos reais de nuvem (ADR 0007) e 5 incidentes reais documentados (`d84a1dc`, `8f2caf4`, `bde0cdc`, `#89`, `b9b4421`).
  - **#133**: Pacote de evidências DevOps & SRE em `docs/devops-sre-evidence-pack.md` indexando Terraform IaC, runs 17/17 do GitHub Actions, 7 dashboards Grafana, SLOs/runbooks, post-mortem Maven HTTP 429, DR restore drill de 6s e baseline k6 (`102,32 ms` p95 / `89,74 req/s`).
  - **#131**: Roteiro cronometrado em inglês (155s / 2m35s), storyboard cena a cena e checklist de reset sintético zero-PII em `docs/demo-video-script.md` *(gravação em tela permanece aberta para execução pelo proprietário)*.
  - **#134**: Atualização dos 19 tópicos de domínio técnico em `docs/learning-roadmap.md` (corrigindo 6 caminhos legados detectados automaticamente e incorporando arquivos reais de AWS/Terraform, Observabilidade, Outbox, Flyway e ADRs `0001`–`0012`), 100% validados por `python3 scripts/verify-portfolio-links.py --check-backticks docs/learning-roadmap.md`.
