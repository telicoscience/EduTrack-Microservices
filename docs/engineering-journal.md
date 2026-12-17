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



