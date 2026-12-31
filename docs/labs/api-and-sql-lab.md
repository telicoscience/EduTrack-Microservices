# EduTrack — Laboratório de testes de API e investigação de banco de dados

## 1. Objetivo

Este laboratório tem como objetivo desenvolver habilidades práticas de investigação de sistemas utilizando o projeto EduTrack.

O treinamento simula situações comuns na rotina de desenvolvedores backend, profissionais de suporte técnico, analistas de sistemas e engenheiros SRE.

Durante os exercícios, serão realizadas operações pela API REST e consultas diretamente nos bancos de dados PostgreSQL para verificar o comportamento da aplicação.

### Competências trabalhadas

- Consumo de APIs REST com curl.
- Interpretação de códigos HTTP.
- Investigação de inconsistências.
- Validação de dados persistidos.
- Consultas SQL utilizadas em ambiente profissional.
- Investigação de relacionamentos entre entidades.
- Diagnóstico de problemas em microsserviços.
- Verificação de regras de negócio.
- Análise de histórico de alterações.
- Investigação de duplicidades.
- Análise básica de desempenho.
- Identificação de registros pendentes.

---

# 2. Conhecendo o ambiente

O EduTrack utiliza uma arquitetura de microsserviços com bancos de dados independentes.

## 2.1. Serviços disponíveis

| Serviço | Porta HTTP | Banco de dados | Porta PostgreSQL |
|---|---:|---|---:|
| student-service | 8081 | student_db | 5433 |
| classroom-service | 8082 | classroom_db | 5434 |
| activity-service | 8083 | activity_db | 5435 |
| grade-service | 8084 | grade_db | 5436 |

## 2.2. Responsabilidades

### student-service

Responsável por informações dos estudantes e responsáveis.

Principais recursos:

- Students
- Guardians
- Guardian Relationships

### classroom-service

Responsável pela organização acadêmica.

Principais recursos:

- Classrooms
- Subjects
- Academic Periods
- Teachers
- Teaching Assignments
- Enrollments

### activity-service

Responsável pelas atividades acadêmicas.

Principais recursos:

- Avaliações.
- Trabalhos.
- Atividades.
- Agendamento.
- Publicação de atividades.

### grade-service

Responsável pelo gerenciamento de notas e resultados acadêmicos.

Principais recursos:

- Grades
- Grade History
- Grading Policies
- Report Cards

## 2.3. Arquitetura de referência

```mermaid
flowchart TD
    F[Frontend] --> S[Student Service]
    F --> C[Classroom Service]
    F --> A[Activity Service]
    F --> G[Grade Service]

    S --> SD[(student_db)]
    C --> CD[(classroom_db)]
    A --> AD[(activity_db)]
    G --> GD[(grade_db)]

    C --> S
    A --> C
    G --> S
    G --> A
```

### Conceito importante

Cada microsserviço possui seu próprio banco de dados.

Uma matrícula contém o identificador do estudante, mas os dados pessoais desse estudante pertencem ao student-service.

Por isso, uma consulta como a seguinte não funciona diretamente entre os bancos independentes do EduTrack.

```sql
SELECT *
FROM students s
JOIN enrollments e
    ON s.id = e.student_id;
```

A tabela `students` pertence ao `student_db`.

A tabela `enrollments` pertence ao `classroom_db`.

Essa separação é uma característica importante da arquitetura Database per Service.

Durante uma investigação, o desenvolvedor precisa seguir os identificadores entre os serviços.

---

# 3. Preparação do ambiente

## 3.1. Ferramentas necessárias

- Linux.
- Docker.
- Docker Compose.
- Java compatível com o projeto.
- Maven Wrapper.
- PostgreSQL Client.
- curl.
- jq.
- Bash.

Em distribuições Debian ou Ubuntu, instale as ferramentas de consulta com:

```bash
sudo apt update

sudo apt install -y \
  curl \
  jq \
  postgresql-client
```

Verifique as instalações.

```bash
curl --version
```

```bash
jq --version
```

```bash
psql --version
```

```bash
docker --version
```

```bash
docker compose version
```

```bash
java --version
```

## 3.2. Verificar a versão do projeto

Na raiz do repositório:

```bash
git status
```

```bash
git branch --show-current
```

```bash
git log -1 --oneline
```

Atualize as referências remotas.

```bash
git fetch origin
```

Verifique se existem atualizações na main.

```bash
git log HEAD..origin/main --oneline
```

Caso esteja na main, com o ambiente de trabalho limpo:

```bash
git pull --ff-only origin main
```

## 3.3. Subir a infraestrutura

Na raiz do projeto:

```bash
test -f .env || cp .env.example .env
```

Confira as variáveis de ambiente configuradas antes de iniciar os serviços.

```bash
docker compose up -d
```

Verifique os contêineres.

```bash
docker compose ps
```

Outra forma de visualizar os contêineres:

```bash
docker ps
```

Uma visualização mais organizada:

```bash
docker ps --format \
"table {{.Names}}\t{{.Status}}\t{{.Ports}}"
```

### Resultado esperado

Os contêineres correspondentes aos bancos devem estar em execução.

- student-db
- classroom-db
- activity-db
- grade-db

O projeto também possui infraestrutura RabbitMQ.

## 3.4. Iniciar os microsserviços

Abra quatro terminais a partir da raiz do projeto.

### Terminal 1 — Student Service

```bash
cd student-service

./mvnw spring-boot:run
```

### Terminal 2 — Classroom Service

```bash
cd classroom-service

./mvnw spring-boot:run
```

### Terminal 3 — Activity Service

```bash
cd activity-service

./mvnw spring-boot:run
```

### Terminal 4 — Grade Service

```bash
cd grade-service

./mvnw spring-boot:run
```

Utilize um quinto terminal para executar os exercícios.

---

# 4. Configuração do terminal de testes

Os comandos a seguir devem ser executados no mesmo terminal Bash durante o treinamento.

Caso utilize Zsh, entre em uma sessão Bash.

```bash
bash
```

Defina as URLs dos serviços.

```bash
export STUDENT_API="http://localhost:8081"

export CLASSROOM_API="http://localhost:8082"

export ACTIVITY_API="http://localhost:8083"

export GRADE_API="http://localhost:8084"
```

Crie um identificador para esta execução do laboratório.

```bash
export LAB_ID=$(date +%s)
```

Confira o identificador.

```bash
echo "$LAB_ID"
```

Esse valor será utilizado para evitar conflitos com registros criados em treinamentos anteriores.

## 4.1. Função auxiliar para operações POST

Crie uma função que facilite o envio de requisições JSON.

```bash
post_json() {
  curl -sS --fail-with-body \
    -X POST "$1" \
    -H "Content-Type: application/json" \
    -d "$2"
}
```

Habilite a propagação de falhas em pipelines.

```bash
set -o pipefail
```

## 4.2. Função auxiliar para conexão com PostgreSQL

Na raiz do projeto, defina a seguinte função.

```bash
edudb() {
  local service="$1"
  shift

  docker compose exec -T "${service}-db" \
    sh -c '
      export PGOPTIONS="-c default_transaction_read_only=on"
      exec psql \
        -X \
        -U "$POSTGRES_USER" \
        -d "$POSTGRES_DB" \
        -v ON_ERROR_STOP=1 \
        "$@"
    ' sh \
    -v aluno="${STUDENT_ID:-}" \
    -v aluno2="${STUDENT2_ID:-}" \
    -v turma="${CLASSROOM_ID:-}" \
    -v turma2="${CLASSROOM2_ID:-}" \
    -v periodo="${PERIOD_ID:-}" \
    -v disciplina="${SUBJECT_ID:-}" \
    -v matricula="${ENROLLMENT_ID:-}" \
    -v atividade="${ACTIVITY_ID:-}" \
    -v nota="${GRADE_ID:-}" \
    "$@"
}
```

Essa função permite executar consultas SQL diretamente pelo terminal, sem precisar informar a senha do PostgreSQL em cada exercício.

Exemplo de utilização:

```bash
edudb student <<'SQL'
SELECT current_database();
SQL
```

Resultado esperado:

```text
student_db
```

Faça o mesmo com os demais bancos.

```bash
edudb classroom <<'SQL'
SELECT current_database();
SQL
```

```bash
edudb activity <<'SQL'
SELECT current_database();
SQL
```

```bash
edudb grade <<'SQL'
SELECT current_database();
SQL
```

A função utiliza sessões de leitura para evitar alterações acidentais durante as investigações.

## 4.3. Conexão utilizando DBeaver ou outro cliente SQL

Também é possível realizar todos os exercícios SQL pelo DBeaver, DataGrip ou pgAdmin.

Utilize as seguintes configurações:

| Configuração | Valor |
|---|---|
| Host | localhost |
| Porta | Conforme o serviço |
| Database | Conforme o serviço |
| Usuário | POSTGRES_USER do .env |
| Senha | POSTGRES_PASSWORD do .env |

Nos exemplos deste laboratório, variáveis como `:aluno` e `:turma` representam IDs capturados pelo terminal.

Ao executar manualmente no cliente SQL, substitua essas variáveis pelos valores correspondentes.

---

# 5. Laboratório 01 — Verificar disponibilidade dos serviços

## Nível

Iniciante.

## Situação profissional

Um usuário informa que o sistema está apresentando problemas para carregar informações.

Antes de investigar o código Java, precisamos descobrir quais serviços estão respondendo.

## 5.1. Testar o Student Service

```bash
curl -i "$STUDENT_API/students"
```

## 5.2. Testar o Classroom Service

```bash
curl -i "$CLASSROOM_API/classrooms"
```

## 5.3. Testar o Activity Service

```bash
curl -i "$ACTIVITY_API/activities"
```

## 5.4. Testar o Grade Service

```bash
curl -i "$GRADE_API/grades"
```

## 5.5. Verificar somente o código HTTP

```bash
curl -sS \
  -o /dev/null \
  -w "%{http_code}\n" \
  "$STUDENT_API/students"
```

Resultado esperado:

```text
200
```

## 5.6. Verificar todos os serviços automaticamente

```bash
for endpoint in \
  "$STUDENT_API/students" \
  "$CLASSROOM_API/classrooms" \
  "$ACTIVITY_API/activities" \
  "$GRADE_API/grades"
do
  curl -sS \
    --max-time 10 \
    -o /dev/null \
    -w "$endpoint | HTTP %{http_code} | %{time_total}s\n" \
    "$endpoint"
done
```

## 5.7. Interpretar os resultados

| Código | Significado |
|---|---|
| 200 | Requisição processada com sucesso |
| 201 | Recurso criado |
| 204 | Sucesso sem conteúdo de resposta |
| 400 | Requisição inválida |
| 401 | Autenticação necessária |
| 403 | Acesso proibido |
| 404 | Recurso ou rota inexistente |
| 409 | Conflito com o estado atual |
| 500 | Erro interno |
| 503 | Serviço ou dependência indisponível |
| 000 | curl não recebeu uma resposta HTTP válida |

## 5.8. Verificar portas abertas

```bash
ss -ltn | grep -E ':(8081|8082|8083|8084|5433|5434|5435|5436)\b'
```

### Perguntas de investigação

1. Todos os serviços estão respondendo?
2. Qual deles apresenta maior tempo de resposta?
3. Um serviço pode estar executando e retornar HTTP 500?
4. Qual a diferença entre HTTP 503 e uma conexão recusada?
5. Uma resposta HTTP 200 garante que os dados estão corretos?

---

# 6. Laboratório 02 — Inspecionar o banco de dados

## Nível

Iniciante.

## Situação profissional

Você entrou em um projeto que já está em desenvolvimento e precisa descobrir como os dados estão organizados.

## 6.1. Listar tabelas

Banco:

`student_db`

```bash
edudb student <<'SQL'
SELECT
    table_schema,
    table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_type = 'BASE TABLE'
ORDER BY table_name;
SQL
```

Repita a mesma investigação no banco acadêmico.

```bash
edudb classroom <<'SQL'
SELECT
    table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_type = 'BASE TABLE'
ORDER BY table_name;
SQL
```

## 6.2. Descobrir as colunas de uma tabela

```bash
edudb student <<'SQL'
SELECT
    column_name,
    data_type,
    is_nullable,
    character_maximum_length
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name = 'students'
ORDER BY ordinal_position;
SQL
```

Essa consulta permite descobrir:

- Nome das colunas.
- Tipo dos dados.
- Campos que aceitam valores nulos.
- Limites de tamanho.

## 6.3. Descobrir restrições

```bash
edudb classroom <<'SQL'
SELECT
    table_name,
    constraint_name,
    constraint_type
FROM information_schema.table_constraints
WHERE table_schema = 'public'
ORDER BY table_name, constraint_type;
SQL
```

## 6.4. Descobrir índices existentes

```bash
edudb classroom <<'SQL'
SELECT
    tablename,
    indexname,
    indexdef
FROM pg_indexes
WHERE schemaname = 'public'
ORDER BY tablename;
SQL
```

## 6.5. Descobrir o tamanho das tabelas

```bash
edudb classroom <<'SQL'
SELECT
    relname AS tabela,
    pg_size_pretty(
        pg_total_relation_size(relid)
    ) AS tamanho
FROM pg_stat_user_tables
ORDER BY pg_total_relation_size(relid) DESC;
SQL
```

### Desafio

Descubra:

1. Quais tabelas possuem chaves estrangeiras?
2. Quais possuem restrições UNIQUE?
3. Quais colunas da tabela enrollments são obrigatórias?
4. Existe algum índice relacionado aos estudantes?
5. Qual tabela ocupa mais espaço?

---

# 7. Laboratório 03 — Cadastro e investigação de estudantes

## Nível

Iniciante.

## Situação profissional

A secretaria informa que cadastrou uma estudante, mas não consegue localizar seu registro.

Precisamos verificar a API e o banco de dados.

## 7.1. Cadastrar uma estudante

```bash
STUDENT_RESPONSE=$(post_json \
  "$STUDENT_API/students" \
  "{
    \"name\": \"Ana Laboratorio $LAB_ID\",
    \"registration\": \"LAB$LAB_ID\",
    \"grade\": \"6 ano\",
    \"classGroup\": \"A\",
    \"shift\": \"Morning\",
    \"status\": \"ACTIVE\"
  }")
```

Visualize a resposta.

```bash
echo "$STUDENT_RESPONSE" | jq
```

Capture o ID retornado.

```bash
export STUDENT_ID=$(
  echo "$STUDENT_RESPONSE" | jq -er '.id'
)
```

```bash
echo "ID da estudante: $STUDENT_ID"
```

Não prossiga se o ID estiver vazio ou se a API tiver retornado um erro.

## 7.2. Consultar estudante pelo ID

```bash
curl -sS \
  "$STUDENT_API/students/$STUDENT_ID" | jq
```

## 7.3. Pesquisar estudante pelo nome

```bash
curl -sS -G \
  "$STUDENT_API/students/search" \
  --data-urlencode "name=Ana Laboratorio $LAB_ID" | jq
```

## 7.4. Verificar o cadastro diretamente no banco

```bash
edudb student <<'SQL'
SELECT
    id,
    name,
    registration,
    grade,
    class_group,
    shift,
    status
FROM students
WHERE id = :aluno;
SQL
```

### Resultado esperado

Uma única linha com os dados cadastrados.

## 7.5. Pesquisar nomes parcialmente

```sql
SELECT
    id,
    name,
    registration
FROM students
WHERE name ILIKE '%ana%'
ORDER BY name;
```

### Conceito

O operador ILIKE permite realizar buscas textuais sem diferenciar letras maiúsculas de minúsculas no PostgreSQL.

## 7.6. Localizar estudantes sem registro escolar

```sql
SELECT
    id,
    name,
    registration
FROM students
WHERE registration IS NULL
   OR TRIM(registration) = '';
```

## 7.7. Localizar números de registro duplicados

```sql
SELECT
    registration,
    COUNT(*) AS quantidade
FROM students
WHERE NULLIF(TRIM(registration), '') IS NOT NULL
GROUP BY registration
HAVING COUNT(*) > 1
ORDER BY quantidade DESC;
```

## 7.8. Localizar registros com nomes semelhantes

```sql
SELECT
    LOWER(TRIM(name)) AS nome_normalizado,
    COUNT(*) AS quantidade
FROM students
GROUP BY LOWER(TRIM(name))
HAVING COUNT(*) > 1;
```

Nomes iguais são candidatos à investigação. Pessoas diferentes podem possuir o mesmo nome.

## 7.9. Contar estudantes por situação

```sql
SELECT
    status,
    COUNT(*) AS quantidade
FROM students
GROUP BY status
ORDER BY quantidade DESC;
```

## 7.10. Investigar registros cadastrados com maiores IDs

```sql
SELECT
    id,
    name,
    registration
FROM students
ORDER BY id DESC
LIMIT 10;
```

O maior ID é uma aproximação da ordem de criação quando a aplicação utiliza identificadores sequenciais. Para determinar a data exata de cadastro, seria necessário um campo temporal apropriado.

### Desafio

Escreva uma consulta que retorne:

- Estudantes do sexto ano.
- Situação ACTIVE.
- Nome contendo a letra A.
- Resultados ordenados alfabeticamente.
- Limite de 20 registros.

### Resolução

```sql
SELECT
    id,
    name,
    registration,
    grade,
    status
FROM students
WHERE grade = '6 ano'
  AND status = 'ACTIVE'
  AND name ILIKE '%a%'
ORDER BY name
LIMIT 20;
```

---

# 8. Laboratório 04 — Validação de dados inválidos

## Nível

Iniciante.

## Situação profissional

A equipe de suporte suspeita que o sistema esteja permitindo cadastros incompletos.

Precisamos verificar as validações da API.

## 8.1. Tentar cadastrar estudante sem nome

```bash
curl -i \
  -X POST "$STUDENT_API/students" \
  -H "Content-Type: application/json" \
  -d '{}'
```

Resultado esperado:

```text
HTTP 400
```

## 8.2. Tentar cadastrar estudante com nome vazio

```bash
curl -i \
  -X POST "$STUDENT_API/students" \
  -H "Content-Type: application/json" \
  -d '{
    "name": ""
  }'
```

## 8.3. Tentar cadastrar estudante com espaços

```bash
curl -i \
  -X POST "$STUDENT_API/students" \
  -H "Content-Type: application/json" \
  -d '{
    "name": "    "
  }'
```

## 8.4. Verificar se registros inválidos foram persistidos

```sql
SELECT
    id,
    name
FROM students
WHERE name IS NULL
   OR TRIM(name) = '';
```

## 8.5. Consultar estudante inexistente

```bash
curl -i \
  "$STUDENT_API/students/999999999"
```

Resultado esperado, caso o identificador não exista:

```text
HTTP 404
```

### Conceito aplicado no Spring Boot

O DTO de criação do estudante utiliza validação de nome obrigatório.

```java
@NotBlank
private String name;
```

O controller utiliza:

```java
@Valid
@RequestBody
```

Durante esse teste, observe o comportamento da aplicação antes que a operação de persistência seja executada.

### Perguntas

1. A validação foi realizada pela API?
2. O banco também possui restrição para esse campo?
3. A API retorna uma mensagem compreensível?
4. Um cadastro inválido chegou ao banco?

---

# 9. Laboratório 05 — Cadastro e investigação de turmas

## Nível

Iniciante.

## Situação profissional

A escola precisa cadastrar duas turmas e acompanhar a capacidade de cada uma.

## 9.1. Criar turma A

```bash
CLASSROOM_RESPONSE=$(post_json \
  "$CLASSROOM_API/classrooms" \
  "{
    \"name\": \"A$LAB_ID\",
    \"grade\": \"6 ano\",
    \"schoolYear\": 2026,
    \"shift\": \"Morning\",
    \"capacity\": 2,
    \"schoolCode\": \"LAB\"
  }")
```

```bash
echo "$CLASSROOM_RESPONSE" | jq
```

```bash
export CLASSROOM_ID=$(
  echo "$CLASSROOM_RESPONSE" | jq -er '.id'
)
```

## 9.2. Criar turma B

```bash
CLASSROOM2_RESPONSE=$(post_json \
  "$CLASSROOM_API/classrooms" \
  "{
    \"name\": \"B$LAB_ID\",
    \"grade\": \"6 ano\",
    \"schoolYear\": 2026,
    \"shift\": \"Afternoon\",
    \"capacity\": 2,
    \"schoolCode\": \"LAB\"
  }")
```

```bash
export CLASSROOM2_ID=$(
  echo "$CLASSROOM2_RESPONSE" | jq -er '.id'
)
```

Confira os identificadores.

```bash
echo "Turma A: $CLASSROOM_ID"

echo "Turma B: $CLASSROOM2_ID"
```

## 9.3. Consultar turma pelo ID

```bash
curl -sS \
  "$CLASSROOM_API/classrooms/$CLASSROOM_ID" | jq
```

## 9.4. Investigar as turmas no banco

```bash
edudb classroom <<'SQL'
SELECT
    id,
    name,
    grade,
    school_year,
    shift,
    capacity,
    school_code
FROM classrooms
WHERE id IN (:turma, :turma2);
SQL
```

## 9.5. Quantas turmas existem por ano letivo?

```sql
SELECT
    school_year,
    COUNT(*) AS total_turmas
FROM classrooms
GROUP BY school_year
ORDER BY school_year DESC;
```

## 9.6. Qual a capacidade total por turno?

```sql
SELECT
    shift,
    COUNT(*) AS turmas,
    SUM(capacity) AS vagas_configuradas
FROM classrooms
WHERE school_year = 2026
GROUP BY shift
ORDER BY vagas_configuradas DESC;
```

## 9.7. Existem turmas sem capacidade definida?

```sql
SELECT
    id,
    name,
    grade,
    capacity
FROM classrooms
WHERE capacity IS NULL
   OR capacity <= 0;
```

Uma capacidade nula deve ser interpretada conforme a regra de negócio. O serviço permite tratar turmas sem limite configurado.

## 9.8. Investigar possíveis turmas duplicadas

```sql
SELECT
    school_code,
    school_year,
    grade,
    name,
    shift,
    COUNT(*) AS quantidade
FROM classrooms
GROUP BY
    school_code,
    school_year,
    grade,
    name,
    shift
HAVING COUNT(*) > 1;
```

---

# 10. Laboratório 06 — Períodos acadêmicos

## Nível

Iniciante.

## Situação profissional

Uma escola precisa iniciar um período acadêmico para permitir matrículas e avaliações.

## 10.1. Criar período acadêmico

```bash
PERIOD_RESPONSE=$(post_json \
  "$CLASSROOM_API/academic-periods" \
  "{
    \"code\": \"P$LAB_ID\",
    \"name\": \"Semestre Laboratorio $LAB_ID\",
    \"schoolYear\": 2026,
    \"periodType\": \"SEMESTER\",
    \"startDate\": \"2026-02-02\",
    \"endDate\": \"2026-06-30\",
    \"status\": \"ACTIVE\",
    \"schoolCode\": \"LAB\"
  }")
```

```bash
echo "$PERIOD_RESPONSE" | jq
```

```bash
export PERIOD_ID=$(
  echo "$PERIOD_RESPONSE" | jq -er '.id'
)
```

## 10.2. Consultar os períodos

```bash
curl -sS \
  "$CLASSROOM_API/academic-periods" | jq
```

## 10.3. Consultar o período no banco

```bash
edudb classroom <<'SQL'
SELECT
    id,
    code,
    name,
    school_year,
    start_date,
    end_date,
    status
FROM academic_periods
WHERE id = :periodo;
SQL
```

## 10.4. Localizar períodos com datas inconsistentes

```sql
SELECT
    id,
    name,
    start_date,
    end_date
FROM academic_periods
WHERE end_date < start_date;
```

## 10.5. Localizar períodos ativos cuja data final já passou

```sql
SELECT
    id,
    name,
    end_date,
    CURRENT_DATE - end_date AS dias_decorridos
FROM academic_periods
WHERE status = 'ACTIVE'
  AND end_date < CURRENT_DATE
ORDER BY end_date;
```

O resultado merece investigação. O fechamento de um período pode depender de uma operação administrativa.

O próprio período fictício deste laboratório pode aparecer nessa consulta.

## 10.6. Calcular a duração dos períodos

```sql
SELECT
    id,
    name,
    start_date,
    end_date,
    end_date - start_date + 1 AS dias_corridos
FROM academic_periods
ORDER BY start_date;
```

## 10.7. Testar uma data inválida pela API

```bash
curl -i \
  -X POST "$CLASSROOM_API/academic-periods" \
  -H "Content-Type: application/json" \
  -d "{
    \"code\": \"ERR$LAB_ID\",
    \"name\": \"Periodo Invalido\",
    \"schoolYear\": 2026,
    \"periodType\": \"SEMESTER\",
    \"startDate\": \"2026-06-30\",
    \"endDate\": \"2026-02-01\",
    \"status\": \"ACTIVE\",
    \"schoolCode\": \"LAB\"
  }"
```

Resultado esperado:

A API deve rejeitar a requisição.

---

# 11. Laboratório 07 — Matrículas e integração entre microsserviços

## Nível

Intermediário.

## Situação profissional

Uma estudante foi cadastrada na escola e precisa ser matriculada em uma turma.

O classroom-service deve verificar a existência da estudante no student-service.

## 11.1. Conferir os dados disponíveis

```bash
echo "Estudante: $STUDENT_ID"

echo "Turma: $CLASSROOM_ID"

echo "Periodo: $PERIOD_ID"
```

## 11.2. Criar uma matrícula

```bash
ENROLLMENT_PAYLOAD="{
  \"studentId\": $STUDENT_ID,
  \"classroomId\": $CLASSROOM_ID,
  \"academicPeriodId\": $PERIOD_ID,
  \"enrollmentDate\": \"2026-02-05\"
}"
```

```bash
ENROLLMENT_RESPONSE=$(post_json \
  "$CLASSROOM_API/enrollments" \
  "$ENROLLMENT_PAYLOAD")
```

```bash
echo "$ENROLLMENT_RESPONSE" | jq
```

```bash
export ENROLLMENT_ID=$(
  echo "$ENROLLMENT_RESPONSE" | jq -er '.id'
)
```

## 11.3. Consultar a matrícula pela API

```bash
curl -sS \
  "$CLASSROOM_API/enrollments/$ENROLLMENT_ID" | jq
```

## 11.4. Consultar as matrículas da estudante

```bash
curl -sS \
  "$CLASSROOM_API/enrollments?studentId=$STUDENT_ID" | jq
```

## 11.5. Investigar a matrícula no banco

```bash
edudb classroom <<'SQL'
SELECT
    id,
    student_id,
    classroom_id,
    academic_period_id,
    enrollment_date,
    status
FROM enrollments
WHERE student_id = :aluno;
SQL
```

## 11.6. Investigar a matrícula com JOIN

```bash
edudb classroom <<'SQL'
SELECT
    e.id AS matricula,
    e.student_id AS estudante,
    c.name AS turma,
    c.grade AS serie,
    c.shift AS turno,
    p.name AS periodo,
    e.enrollment_date AS data_matricula,
    e.status AS situacao
FROM enrollments e
INNER JOIN classrooms c
    ON e.classroom_id = c.id
INNER JOIN academic_periods p
    ON e.academic_period_id = p.id
WHERE e.student_id = :aluno;
SQL
```

### O que está acontecendo?

A tabela enrollments contém os identificadores das turmas e períodos.

O JOIN permite recuperar as informações correspondentes.

### Entidades envolvidas

```mermaid
erDiagram
    CLASSROOMS ||--o{ ENROLLMENTS : possui
    ACADEMIC_PERIODS ||--o{ ENROLLMENTS : organiza

    CLASSROOMS {
        bigint id
        string name
        string grade
        int capacity
    }

    ENROLLMENTS {
        bigint id
        bigint student_id
        bigint classroom_id
        bigint academic_period_id
        string status
    }

    ACADEMIC_PERIODS {
        bigint id
        string name
        string status
    }
```

## 11.7. Tentar matricular uma estudante inexistente

```bash
curl -i \
  -X POST "$CLASSROOM_API/enrollments" \
  -H "Content-Type: application/json" \
  -d "{
    \"studentId\": 999999999,
    \"classroomId\": $CLASSROOM_ID,
    \"academicPeriodId\": $PERIOD_ID,
    \"enrollmentDate\": \"2026-02-05\"
  }"
```

Resultado esperado, caso o ID não exista:

```text
HTTP 404
```

### Investigação

O classroom-service precisa consultar o student-service antes de concluir a matrícula.

Esse é um exemplo de validação distribuída entre microsserviços.

---

# 12. Laboratório 08 — Investigação de matrículas duplicadas

## Nível

Intermediário.

## Situação profissional

A secretaria relata que uma estudante aparece matriculada duas vezes no mesmo período acadêmico.

## 12.1. Repetir uma matrícula existente

```bash
curl -i \
  -X POST "$CLASSROOM_API/enrollments" \
  -H "Content-Type: application/json" \
  -d "$ENROLLMENT_PAYLOAD"
```

Resultado esperado:

```text
HTTP 409 Conflict
```

## 12.2. Verificar quantas matrículas existem

```bash
edudb classroom <<'SQL'
SELECT
    student_id,
    academic_period_id,
    COUNT(*) AS quantidade
FROM enrollments
WHERE student_id = :aluno
  AND academic_period_id = :periodo
  AND status = 'ACTIVE'
GROUP BY
    student_id,
    academic_period_id;
SQL
```

Resultado esperado:

Uma matrícula ativa.

## 12.3. Investigar duplicidades em todo o sistema

```sql
SELECT
    student_id,
    academic_period_id,
    COUNT(*) AS matriculas_ativas
FROM enrollments
WHERE status = 'ACTIVE'
GROUP BY
    student_id,
    academic_period_id
HAVING COUNT(*) > 1
ORDER BY matriculas_ativas DESC;
```

Resultado esperado:

Nenhuma linha.

## 12.4. Descobrir em quais turmas estão as duplicidades

```sql
SELECT
    student_id,
    academic_period_id,
    COUNT(*) AS quantidade,
    ARRAY_AGG(classroom_id ORDER BY classroom_id) AS turmas
FROM enrollments
WHERE status = 'ACTIVE'
GROUP BY
    student_id,
    academic_period_id
HAVING COUNT(*) > 1;
```

### Conceitos trabalhados

- GROUP BY.
- HAVING.
- COUNT.
- ARRAY_AGG.
- Regras de unicidade.
- Integridade de dados.

### Pergunta importante

Por que não incluir classroom_id no GROUP BY?

Porque queremos identificar estudantes com mais de uma matrícula ativa no mesmo período, inclusive quando as matrículas pertencem a turmas diferentes.

---

# 13. Laboratório 09 — Capacidade das turmas

## Nível

Intermediário.

## Situação profissional

A direção precisa descobrir quantas vagas existem em cada turma.

## 13.1. Contar matrículas ativas

```bash
edudb classroom <<'SQL'
SELECT
    classroom_id,
    COUNT(*) AS estudantes
FROM enrollments
WHERE status = 'ACTIVE'
  AND academic_period_id = :periodo
GROUP BY classroom_id;
SQL
```

Essa consulta possui uma limitação.

As turmas sem estudantes não aparecem no resultado.

## 13.2. Incluir turmas vazias utilizando LEFT JOIN

```bash
edudb classroom <<'SQL'
SELECT
    c.id,
    c.name,
    c.capacity,
    COUNT(e.id) AS matriculados,
    c.capacity - COUNT(e.id) AS vagas_disponiveis
FROM classrooms c
LEFT JOIN enrollments e
    ON c.id = e.classroom_id
   AND e.status = 'ACTIVE'
   AND e.academic_period_id = :periodo
WHERE c.id IN (:turma, :turma2)
GROUP BY
    c.id,
    c.name,
    c.capacity
ORDER BY c.name;
SQL
```

### Resultado esperado

| Turma | Capacidade | Matriculados | Vagas |
|---|---:|---:|---:|
| A | 2 | 1 | 1 |
| B | 2 | 0 | 2 |

## 13.3. Calcular percentual de ocupação

```bash
edudb classroom <<'SQL'
SELECT
    c.id,
    c.name,
    c.capacity,
    COUNT(e.id) AS matriculados,
    ROUND(
        COUNT(e.id) * 100.0 /
        NULLIF(c.capacity, 0),
        2
    ) AS ocupacao_percentual
FROM classrooms c
LEFT JOIN enrollments e
    ON c.id = e.classroom_id
   AND e.status = 'ACTIVE'
   AND e.academic_period_id = :periodo
WHERE c.id IN (:turma, :turma2)
GROUP BY c.id
ORDER BY ocupacao_percentual DESC;
SQL
```

## 13.4. Encontrar turmas acima da capacidade

```sql
SELECT
    c.id,
    c.name,
    e.academic_period_id,
    c.capacity,
    COUNT(e.id) AS matriculados
FROM classrooms c
JOIN enrollments e
    ON e.classroom_id = c.id
WHERE e.status = 'ACTIVE'
  AND c.capacity IS NOT NULL
GROUP BY
    c.id,
    e.academic_period_id
HAVING COUNT(e.id) > c.capacity;
```

## 13.5. Classificar a situação das turmas

```bash
edudb classroom <<'SQL'
SELECT
    c.name,
    c.capacity,
    COUNT(e.id) AS matriculados,
    CASE
        WHEN c.capacity IS NULL
            THEN 'SEM LIMITE CONFIGURADO'
        WHEN COUNT(e.id) > c.capacity
            THEN 'ACIMA DA CAPACIDADE'
        WHEN COUNT(e.id) = c.capacity
            THEN 'LOTADA'
        WHEN COUNT(e.id) = 0
            THEN 'VAZIA'
        ELSE 'COM VAGAS'
    END AS situacao
FROM classrooms c
LEFT JOIN enrollments e
    ON e.classroom_id = c.id
   AND e.status = 'ACTIVE'
   AND e.academic_period_id = :periodo
WHERE c.id IN (:turma, :turma2)
GROUP BY c.id;
SQL
```

### Exercício de investigação

Altere a consulta e substitua:

```sql
COUNT(e.id)
```

por:

```sql
COUNT(*)
```

Observe o que acontece com a turma vazia.

Depois, mova a condição:

```sql
e.status = 'ACTIVE'
```

do ON para o WHERE.

Investigue por que a turma vazia desaparece.

Esse é um erro bastante comum em consultas SQL utilizadas em sistemas reais.

---

# 14. Laboratório 10 — Cadastro de disciplinas e atividades

## Nível

Intermediário.

## Situação profissional

Um professor precisa cadastrar uma avaliação de Matemática para uma turma.

## 14.1. Criar disciplina

```bash
SUBJECT_RESPONSE=$(post_json \
  "$CLASSROOM_API/subjects" \
  "{
    \"code\": \"MAT$LAB_ID\",
    \"name\": \"Matematica $LAB_ID\",
    \"description\": \"Laboratorio EduTrack\",
    \"workloadHours\": 80
  }")
```

```bash
echo "$SUBJECT_RESPONSE" | jq
```

```bash
export SUBJECT_ID=$(
  echo "$SUBJECT_RESPONSE" | jq -er '.id'
)
```

## 14.2. Consultar disciplinas

```bash
curl -sS \
  "$CLASSROOM_API/subjects" | jq
```

## 14.3. Criar uma avaliação

```bash
ACTIVITY_RESPONSE=$(post_json \
  "$ACTIVITY_API/activities" \
  "{
    \"title\": \"Prova de Matematica $LAB_ID\",
    \"description\": \"Numeros naturais\",
    \"type\": \"EXAM\",
    \"classroomId\": $CLASSROOM_ID,
    \"subjectId\": $SUBJECT_ID,
    \"academicPeriodId\": $PERIOD_ID,
    \"maxScore\": 10.00,
    \"weight\": 2.00,
    \"dueDate\": \"2026-04-20\",
    \"dueTime\": \"08:30:00\"
  }")
```

```bash
echo "$ACTIVITY_RESPONSE" | jq
```

```bash
export ACTIVITY_ID=$(
  echo "$ACTIVITY_RESPONSE" | jq -er '.id'
)
```

## 14.4. Consultar a atividade

```bash
curl -sS \
  "$ACTIVITY_API/activities/$ACTIVITY_ID" | jq
```

## 14.5. Consultar as provas da turma

```bash
curl -sS \
  "$ACTIVITY_API/activities/classroom/$CLASSROOM_ID?type=EXAM" | jq
```

## 14.6. Investigar a prova no banco

```bash
edudb activity <<'SQL'
SELECT
    id,
    title,
    type,
    status,
    classroom_id,
    subject_id,
    academic_period_id,
    max_score,
    weight,
    due_date
FROM activities
WHERE id = :atividade;
SQL
```

## 14.7. Publicar a avaliação

```bash
curl -i \
  -X PATCH \
  "$ACTIVITY_API/activities/$ACTIVITY_ID/status" \
  -H "Content-Type: application/json" \
  -d '{
    "status": "PUBLISHED"
  }'
```

## 14.8. Confirmar a publicação no banco

```bash
edudb activity <<'SQL'
SELECT
    id,
    title,
    status
FROM activities
WHERE id = :atividade;
SQL
```

Resultado esperado:

```text
PUBLISHED
```

## 14.9. Contar atividades por situação

```sql
SELECT
    status,
    COUNT(*) AS quantidade
FROM activities
GROUP BY status;
```

## 14.10. Contar atividades por turma e tipo

```sql
SELECT
    classroom_id,
    type,
    COUNT(*) AS quantidade
FROM activities
GROUP BY
    classroom_id,
    type
ORDER BY
    classroom_id,
    quantidade DESC;
```

## 14.11. Encontrar avaliações com prazo vencido

```sql
SELECT
    id,
    title,
    classroom_id,
    due_date,
    CURRENT_DATE - due_date AS dias_desde_prazo
FROM activities
WHERE due_date < CURRENT_DATE
  AND status = 'PUBLISHED'
ORDER BY due_date;
```

## 14.12. Encontrar atividades com valores suspeitos

```sql
SELECT
    id,
    title,
    max_score,
    weight
FROM activities
WHERE max_score <= 0
   OR weight <= 0;
```

### Teste adicional

Tente cadastrar uma avaliação com data posterior ao encerramento do período acadêmico.

```bash
curl -i \
  -X POST "$ACTIVITY_API/activities" \
  -H "Content-Type: application/json" \
  -d "{
    \"title\": \"Prova fora do periodo $LAB_ID\",
    \"type\": \"EXAM\",
    \"classroomId\": $CLASSROOM_ID,
    \"subjectId\": $SUBJECT_ID,
    \"academicPeriodId\": $PERIOD_ID,
    \"maxScore\": 10,
    \"weight\": 1,
    \"dueDate\": \"2026-12-20\",
    \"dueTime\": \"09:00:00\"
  }"
```

A aplicação deve rejeitar uma data fora do intervalo do período.

---

# 15. Laboratório 11 — Lançamento e validação de notas

## Nível

Intermediário.

## Situação profissional

Um professor informa que lançou uma nota, mas o resultado não aparece corretamente.

## 15.1. Tentar lançar nota superior ao valor da avaliação

```bash
curl -i \
  -X POST "$GRADE_API/grades" \
  -H "Content-Type: application/json" \
  -d "{
    \"studentId\": $STUDENT_ID,
    \"activityId\": $ACTIVITY_ID,
    \"score\": 11.00,
    \"status\": \"PUBLISHED\",
    \"reason\": \"Teste de validacao\"
  }"
```

Resultado esperado:

```text
HTTP 400
```

## 15.2. Confirmar que a nota inválida não foi persistida

```bash
edudb grade <<'SQL'
SELECT
    COUNT(*) AS registros
FROM grades
WHERE student_id = :aluno
  AND activity_id = :atividade;
SQL
```

Resultado esperado:

```text
0
```

## 15.3. Lançar uma nota válida

```bash
GRADE_RESPONSE=$(post_json \
  "$GRADE_API/grades" \
  "{
    \"studentId\": $STUDENT_ID,
    \"activityId\": $ACTIVITY_ID,
    \"score\": 8.50,
    \"status\": \"PUBLISHED\",
    \"reason\": \"Correcao inicial\"
  }")
```

```bash
echo "$GRADE_RESPONSE" | jq
```

```bash
export GRADE_ID=$(
  echo "$GRADE_RESPONSE" | jq -er '.id'
)
```

## 15.4. Consultar a nota pela API

```bash
curl -sS \
  "$GRADE_API/grades/$GRADE_ID" | jq
```

## 15.5. Consultar todas as notas da estudante

```bash
curl -sS \
  "$GRADE_API/grades/student/$STUDENT_ID" | jq
```

## 15.6. Consultar a nota diretamente no banco

```bash
edudb grade <<'SQL'
SELECT
    id,
    student_id,
    activity_id,
    classroom_id,
    subject_id,
    academic_period_id,
    score,
    activity_max_score,
    activity_weight,
    status
FROM grades
WHERE id = :nota;
SQL
```

## 15.7. Tentar lançar a mesma nota novamente

```bash
curl -i \
  -X POST "$GRADE_API/grades" \
  -H "Content-Type: application/json" \
  -d "{
    \"studentId\": $STUDENT_ID,
    \"activityId\": $ACTIVITY_ID,
    \"score\": 9.00,
    \"status\": \"PUBLISHED\",
    \"reason\": \"Teste de duplicidade\"
  }"
```

Resultado esperado:

```text
HTTP 409
```

## 15.8. Investigar notas duplicadas

```sql
SELECT
    student_id,
    activity_id,
    COUNT(*) AS quantidade
FROM grades
GROUP BY
    student_id,
    activity_id
HAVING COUNT(*) > 1;
```

## 15.9. Investigar notas acima do valor permitido

```sql
SELECT
    id,
    student_id,
    activity_id,
    score,
    activity_max_score
FROM grades
WHERE score > activity_max_score
   OR score < 0;
```

## 15.10. Identificar notas pendentes

```sql
SELECT
    id,
    student_id,
    activity_id,
    status
FROM grades
WHERE score IS NULL;
```

## 15.11. Diferenciar nota zero de nota pendente

```sql
SELECT
    student_id,
    activity_id,
    score,
    CASE
        WHEN score IS NULL
            THEN 'PENDENTE'
        WHEN score = 0
            THEN 'ZERO ATRIBUIDO'
        ELSE 'NOTA ATRIBUIDA'
    END AS situacao
FROM grades;
```

### Conceito importante

Uma nota igual a zero significa que existe uma pontuação registrada.

Uma nota NULL representa ausência de valor.

Também pode existir uma terceira situação, em que nenhum registro de nota foi criado para o estudante.

Esses três casos exigem tratamentos diferentes.

---

# 16. Laboratório 12 — Estatísticas de desempenho

## Nível

Intermediário.

## Situação profissional

A coordenação pedagógica solicita informações sobre o desempenho de uma turma.

## 16.1. Média de uma avaliação

```bash
edudb grade <<'SQL'
SELECT
    activity_id,
    COUNT(score) AS notas_lancadas,
    ROUND(AVG(score), 2) AS media,
    MIN(score) AS menor_nota,
    MAX(score) AS maior_nota
FROM grades
WHERE activity_id = :atividade
  AND status = 'PUBLISHED'
GROUP BY activity_id;
SQL
```

## 16.2. Distribuição de notas

Para avaliações na escala de zero a dez:

```bash
edudb grade <<'SQL'
SELECT
    COUNT(*) FILTER (
        WHERE score < 5
    ) AS abaixo_de_5,

    COUNT(*) FILTER (
        WHERE score >= 5 AND score < 6
    ) AS entre_5_e_6,

    COUNT(*) FILTER (
        WHERE score >= 6 AND score < 8
    ) AS entre_6_e_8,

    COUNT(*) FILTER (
        WHERE score >= 8
    ) AS acima_ou_igual_a_8,

    COUNT(*) FILTER (
        WHERE score IS NULL
    ) AS pendentes

FROM grades
WHERE activity_id = :atividade;
SQL
```

## 16.3. Percentual de estudantes com nota igual ou superior a 6

```bash
edudb grade <<'SQL'
SELECT
    COUNT(score) AS avaliados,

    COUNT(*) FILTER (
        WHERE score >= 6
    ) AS atingiram_referencia,

    ROUND(
        100.0 *
        COUNT(*) FILTER (WHERE score >= 6)
        / NULLIF(COUNT(score), 0),
        2
    ) AS percentual

FROM grades
WHERE activity_id = :atividade
  AND status = 'PUBLISHED';
SQL
```

O valor 6 é uma referência deste exercício. A aprovação acadêmica oficial depende da política de avaliação aplicada pelo sistema.

## 16.4. Média simples por estudante

```bash
edudb grade <<'SQL'
SELECT
    student_id,
    subject_id,
    COUNT(score) AS avaliacoes,
    ROUND(AVG(score), 2) AS media
FROM grades
WHERE classroom_id = :turma
  AND academic_period_id = :periodo
  AND status = 'PUBLISHED'
  AND activity_max_score = 10
GROUP BY
    student_id,
    subject_id
ORDER BY media DESC NULLS LAST;
SQL
```

## 16.5. Média ponderada por estudante

```bash
edudb grade <<'SQL'
SELECT
    student_id,
    subject_id,

    ROUND(
        SUM(score * activity_weight)
        / NULLIF(SUM(activity_weight), 0),
        2
    ) AS media_ponderada

FROM grades
WHERE score IS NOT NULL
  AND status = 'PUBLISHED'
  AND academic_period_id = :periodo
  AND activity_max_score = 10
GROUP BY
    student_id,
    subject_id
ORDER BY media_ponderada DESC;
SQL
```

Esse cálculo permite conferir manualmente uma média ponderada simples para atividades na mesma escala.

Políticas de recuperação, arredondamento e tratamento de notas pendentes podem produzir diferenças em relação ao boletim oficial.

## 16.6. Ranking de uma avaliação

```bash
edudb grade <<'SQL'
SELECT
    student_id,
    score,

    DENSE_RANK() OVER (
        ORDER BY score DESC
    ) AS posicao

FROM grades
WHERE activity_id = :atividade
  AND score IS NOT NULL
  AND status = 'PUBLISHED';
SQL
```

### Conceitos trabalhados

- AVG.
- MIN.
- MAX.
- ROUND.
- FILTER.
- CASE.
- NULLIF.
- SUM.
- DENSE_RANK.
- Funções de janela.

---

# 17. Laboratório 13 — Histórico e auditoria de notas

## Nível

Intermediário.

## Situação profissional

Uma estudante afirma que sua nota era 8,5 e posteriormente foi alterada para 9,0.

Precisamos investigar o histórico.

## 17.1. Consultar a nota atual

```bash
curl -sS \
  "$GRADE_API/grades/$GRADE_ID" | jq
```

## 17.2. Alterar a nota

```bash
curl -i \
  -X PUT "$GRADE_API/grades/$GRADE_ID" \
  -H "Content-Type: application/json" \
  -d '{
    "score": 9.00,
    "status": "PUBLISHED",
    "reason": "Revisao da questao 3"
  }'
```

## 17.3. Consultar o histórico pela API

```bash
curl -sS \
  "$GRADE_API/grades/$GRADE_ID/history" | jq
```

## 17.4. Consultar todo o histórico da estudante

```bash
curl -sS \
  "$GRADE_API/grades/student/$STUDENT_ID/history" | jq
```

## 17.5. Investigar diretamente na tabela de histórico

```bash
edudb grade <<'SQL'
SELECT
    id,
    grade_id,
    student_id,
    previous_score,
    new_score,
    previous_status,
    new_status,
    change_reason,
    changed_at
FROM grade_history
WHERE grade_id = :nota
ORDER BY changed_at DESC, id DESC;
SQL
```

## 17.6. Comparar o histórico com a nota atual

```bash
edudb grade <<'SQL'
SELECT
    g.id AS nota_id,
    g.score AS nota_atual,
    h.previous_score AS nota_anterior,
    h.new_score AS nova_nota,
    h.change_reason AS motivo,
    h.changed_at AS data_alteracao
FROM grades g
JOIN grade_history h
    ON g.id = h.grade_id
WHERE g.id = :nota
ORDER BY h.changed_at DESC, h.id DESC;
SQL
```

## 17.7. Encontrar notas alteradas repetidamente

```sql
SELECT
    grade_id,
    COUNT(*) AS alteracoes,
    MAX(changed_at) AS ultima_alteracao
FROM grade_history
WHERE previous_score IS DISTINCT FROM new_score
  AND previous_status IS NOT NULL
GROUP BY grade_id
HAVING COUNT(*) >= 3
ORDER BY alteracoes DESC;
```

## 17.8. Encontrar alterações sem justificativa registrada

```sql
SELECT
    id,
    grade_id,
    previous_score,
    new_score,
    changed_at
FROM grade_history
WHERE previous_status IS NOT NULL
  AND (
      change_reason IS NULL
      OR TRIM(change_reason) = ''
  );
```

## 17.9. Identificar as alterações nas últimas 24 horas

```sql
SELECT
    grade_id,
    previous_score,
    new_score,
    changed_at,
    change_reason
FROM grade_history
WHERE changed_at >= NOW() - INTERVAL '24 hours'
ORDER BY changed_at DESC;
```

## 17.10. Investigar o último evento de cada nota

```sql
SELECT DISTINCT ON (grade_id)
    grade_id,
    previous_score,
    new_score,
    change_reason,
    changed_at
FROM grade_history
ORDER BY
    grade_id,
    changed_at DESC,
    id DESC;
```

### Observação sobre autoria

A estrutura de GradeHistory analisada registra valores, situações, motivo e data da alteração.

A identificação de quem realizou a alteração depende da implementação de autenticação e do registro do autor do evento. Os campos apresentados não permitem atribuir a alteração a uma pessoa específica.

---

# 18. Laboratório 14 — Boletim e divergência de resultados

## Nível

Intermediário.

## Situação profissional

A nota aparece corretamente no banco de dados, mas o estudante não consegue visualizá-la no boletim.

## 18.1. Consultar o boletim

```bash
curl -sS \
  "$GRADE_API/report-cards/student/$STUDENT_ID?academicPeriodId=$PERIOD_ID" | jq
```

## 18.2. Consultar somente resultados publicados

```bash
curl -sS \
  "$GRADE_API/report-cards/student/$STUDENT_ID?academicPeriodId=$PERIOD_ID&publishedOnly=true" | jq
```

## 18.3. Consultar a média pela API

```bash
curl -sS \
  "$GRADE_API/grades/student/$STUDENT_ID/average?academicPeriodId=$PERIOD_ID&subjectId=$SUBJECT_ID&publishedOnly=true" | jq
```

## 18.4. Investigar a situação das notas

```bash
edudb grade <<'SQL'
SELECT
    student_id,
    activity_id,
    subject_id,
    academic_period_id,
    score,
    status
FROM grades
WHERE student_id = :aluno
ORDER BY academic_period_id, subject_id;
SQL
```

## 18.5. Verificar notas publicadas e rascunhos

```bash
edudb grade <<'SQL'
SELECT
    status,
    COUNT(*) AS quantidade,
    ROUND(AVG(score), 2) AS media
FROM grades
WHERE student_id = :aluno
  AND academic_period_id = :periodo
GROUP BY status;
SQL
```

### Roteiro de diagnóstico

Se uma nota estiver ausente no boletim, investigue:

1. A nota existe na tabela grades?
2. O student_id corresponde ao estudante?
3. O academic_period_id está correto?
4. O subject_id está correto?
5. A nota possui status PUBLISHED?
6. A atividade foi cancelada?
7. Existe alguma política de avaliação aplicável?
8. O boletim está usando o filtro publishedOnly?
9. A API está retornando erro?
10. O frontend recebeu a resposta correta?

---

# 19. Laboratório 15 — Estudantes sem notas

## Nível

Avançado.

## Situação profissional

A direção precisa saber quais estudantes matriculados ainda não receberam nota em determinada avaliação.

Esse problema envolve dois bancos de dados independentes.

- classroom_db.
- grade_db.

## 19.1. Cadastrar um segundo estudante

```bash
STUDENT2_RESPONSE=$(post_json \
  "$STUDENT_API/students" \
  "{
    \"name\": \"Bruno Laboratorio $LAB_ID\",
    \"registration\": \"B$LAB_ID\"
  }")
```

```bash
export STUDENT2_ID=$(
  echo "$STUDENT2_RESPONSE" | jq -er '.id'
)
```

## 19.2. Matricular o segundo estudante

```bash
post_json \
  "$CLASSROOM_API/enrollments" \
  "{
    \"studentId\": $STUDENT2_ID,
    \"classroomId\": $CLASSROOM_ID,
    \"academicPeriodId\": $PERIOD_ID,
    \"enrollmentDate\": \"2026-02-05\"
  }" | jq
```

Não registre uma nota para Bruno.

## 19.3. Consultar estudantes matriculados

```bash
edudb classroom <<'SQL'
SELECT
    student_id
FROM enrollments
WHERE classroom_id = :turma
  AND academic_period_id = :periodo
  AND status = 'ACTIVE'
ORDER BY student_id;
SQL
```

Resultado esperado:

Dois estudantes.

## 19.4. Consultar estudantes que receberam nota

```bash
edudb grade <<'SQL'
SELECT
    student_id,
    score
FROM grades
WHERE activity_id = :atividade
  AND score IS NOT NULL
ORDER BY student_id;
SQL
```

Resultado esperado:

Um estudante.

## 19.5. Cruzar os resultados utilizando Linux

Exporte os identificadores dos estudantes matriculados.

```bash
edudb classroom -qAt <<'SQL' \
  > "matriculados-$LAB_ID.txt"
SELECT DISTINCT student_id
FROM enrollments
WHERE classroom_id = :turma
  AND academic_period_id = :periodo
  AND status = 'ACTIVE';
SQL
```

Exporte os identificadores dos estudantes avaliados.

```bash
edudb grade -qAt <<'SQL' \
  > "avaliados-$LAB_ID.txt"
SELECT DISTINCT student_id
FROM grades
WHERE activity_id = :atividade
  AND score IS NOT NULL;
SQL
```

Compare as listas após confirmar que as duas consultas foram concluídas com sucesso.

```bash
comm -23 \
  <(sort -u "matriculados-$LAB_ID.txt") \
  <(sort -u "avaliados-$LAB_ID.txt")
```

Resultado esperado:

O identificador de Bruno.

## 19.6. Identificar os estudantes pendentes pela API

```bash
comm -23 \
  <(sort -u "matriculados-$LAB_ID.txt") \
  <(sort -u "avaliados-$LAB_ID.txt") |
while read -r id
do
  curl -sS \
    "$STUDENT_API/students/$id" |
    jq '{id, name, registration}'
done
```

Essa operação combina consultas SQL, processamento de arquivos e consumo de API REST.

## 19.7. Investigar notas de estudantes fora da lista atual

```bash
comm -13 \
  <(sort -u "matriculados-$LAB_ID.txt") \
  <(sort -u "avaliados-$LAB_ID.txt")
```

Essa consulta pode identificar estudantes que possuem nota e já não fazem parte da turma.

Uma transferência posterior à avaliação pode explicar o resultado.

---

# 20. Laboratório 16 — Transferência de estudantes

## Nível

Avançado.

## Situação profissional

Uma estudante mudou de turno e foi transferida da turma A para a turma B.

Precisamos verificar se o histórico acadêmico foi preservado.

## 20.1. Consultar a matrícula atual

```bash
curl -sS \
  "$CLASSROOM_API/enrollments/$ENROLLMENT_ID" | jq
```

## 20.2. Transferir a estudante

```bash
curl -i \
  -X POST \
  "$CLASSROOM_API/enrollments/$ENROLLMENT_ID/transfer" \
  -H "Content-Type: application/json" \
  -d "{
    \"targetClassroomId\": $CLASSROOM2_ID,
    \"transferDate\": \"2026-05-01\",
    \"reason\": \"Mudanca de turno\"
  }"
```

## 20.3. Consultar o histórico pela API

```bash
curl -sS \
  "$CLASSROOM_API/enrollments/student/$STUDENT_ID/history" | jq
```

## 20.4. Investigar o histórico diretamente no banco

```bash
edudb classroom <<'SQL'
SELECT
    e.id,
    e.student_id,
    c.name AS turma,
    c.shift AS turno,
    p.name AS periodo,
    e.enrollment_date,
    e.status,
    e.status_reason,
    e.status_changed_at
FROM enrollments e
JOIN classrooms c
    ON e.classroom_id = c.id
JOIN academic_periods p
    ON e.academic_period_id = p.id
WHERE e.student_id = :aluno
  AND e.academic_period_id = :periodo
ORDER BY e.enrollment_date, e.id;
SQL
```

### Resultado esperado

| Turma | Situação |
|---|---|
| A | TRANSFERRED |
| B | ACTIVE |

## 20.5. Confirmar que existe apenas uma matrícula ativa

```bash
edudb classroom <<'SQL'
SELECT
    student_id,
    academic_period_id,
    COUNT(*) FILTER (
        WHERE status = 'ACTIVE'
    ) AS ativas,

    COUNT(*) FILTER (
        WHERE status = 'TRANSFERRED'
    ) AS transferidas

FROM enrollments
WHERE student_id = :aluno
  AND academic_period_id = :periodo
GROUP BY
    student_id,
    academic_period_id;
SQL
```

Resultado esperado:

- Uma matrícula ativa.
- Uma matrícula transferida.

## 20.6. Verificar se a nota anterior foi preservada

```bash
edudb grade <<'SQL'
SELECT
    id,
    student_id,
    classroom_id,
    activity_id,
    score,
    status
FROM grades
WHERE student_id = :aluno;
SQL
```

A nota anterior continua vinculada ao contexto acadêmico da atividade realizada antes da transferência.

### Conceitos trabalhados

- Transações.
- Histórico acadêmico.
- Consistência de dados.
- Mudanças de estado.
- Preservação de registros.
- Integridade entre serviços.

---

# 21. Laboratório 17 — Diagnóstico de indisponibilidade

## Nível

Avançado.

## Situação profissional

O classroom-service está respondendo normalmente, mas novas matrículas estão falhando.

O student-service pode estar indisponível.

Execute este exercício somente no ambiente local de desenvolvimento.

## 21.1. Verificar o funcionamento dos serviços

```bash
curl -i "$STUDENT_API/students/$STUDENT_ID"
```

```bash
curl -i "$CLASSROOM_API/classrooms/$CLASSROOM_ID"
```

## 21.2. Interromper temporariamente o Student Service

No terminal em que o student-service está executando:

```text
CTRL + C
```

## 21.3. Consultar as turmas

```bash
curl -i "$CLASSROOM_API/classrooms"
```

O classroom-service deve continuar respondendo às consultas que utilizam seus próprios dados.

## 21.4. Tentar realizar uma nova matrícula

```bash
curl -i \
  -X POST "$CLASSROOM_API/enrollments" \
  -H "Content-Type: application/json" \
  -d "{
    \"studentId\": 999999998,
    \"classroomId\": $CLASSROOM2_ID,
    \"academicPeriodId\": $PERIOD_ID,
    \"enrollmentDate\": \"2026-05-02\"
  }"
```

Resultado esperado quando a validação remota for executada:

```text
HTTP 503 Service Unavailable
```

## 21.5. Analisar os logs

Observe o terminal do classroom-service.

Procure informações relacionadas a:

- RestClient.
- Connection refused.
- ResourceAccessException.
- Timeout.
- Service Unavailable.

## 21.6. Confirmar que a matrícula não foi persistida

```bash
edudb classroom <<'SQL'
SELECT
    id,
    student_id,
    status
FROM enrollments
WHERE student_id = 999999998
  AND academic_period_id = :periodo;
SQL
```

## 21.7. Restaurar o Student Service

```bash
cd student-service

./mvnw spring-boot:run
```

Após a inicialização, repita a requisição.

Caso o identificador fictício seja inexistente, espera-se HTTP 404.

### Diagnóstico esperado

| Situação | Resultado |
|---|---|
| Student Service disponível e estudante existente | Validação concluída |
| Student Service disponível e estudante inexistente | 404 |
| Student Service indisponível | 503 |

Esse exercício demonstra uma falha de dependência entre microsserviços.

---

# 22. Laboratório 18 — Análise de desempenho SQL

## Nível

Avançado.

## Situação profissional

O sistema começou a apresentar lentidão ao consultar matrículas e históricos.

Precisamos investigar como o PostgreSQL executa as consultas.

## 22.1. Verificar o plano de execução

```bash
edudb classroom <<'SQL'
EXPLAIN
SELECT
    id,
    classroom_id,
    status
FROM enrollments
WHERE student_id = :aluno;
SQL
```

## 22.2. Medir a execução real

```bash
edudb classroom <<'SQL'
EXPLAIN (ANALYZE, BUFFERS)
SELECT
    id,
    classroom_id,
    status
FROM enrollments
WHERE student_id = :aluno;
SQL
```

### Elementos importantes

| Informação | Significado |
|---|---|
| Seq Scan | Varredura sequencial |
| Index Scan | Consulta utilizando índice |
| Bitmap Heap Scan | Leitura de registros identificados por bitmap |
| Planning Time | Tempo utilizado para elaborar o plano |
| Execution Time | Tempo de execução |
| Rows | Quantidade de linhas |
| Buffers | Páginas acessadas durante a consulta |

Uma varredura sequencial pode ser a melhor decisão em tabelas pequenas.

## 22.3. Analisar uma consulta com JOIN

```bash
edudb classroom <<'SQL'
EXPLAIN (ANALYZE, BUFFERS)
SELECT
    e.student_id,
    c.name,
    p.name
FROM enrollments e
JOIN classrooms c
    ON c.id = e.classroom_id
JOIN academic_periods p
    ON p.id = e.academic_period_id
WHERE e.student_id = :aluno
  AND e.status = 'ACTIVE';
SQL
```

## 22.4. Verificar índices de matrículas

```sql
SELECT
    indexname,
    indexdef
FROM pg_indexes
WHERE schemaname = 'public'
  AND tablename = 'enrollments';
```

## 22.5. Verificar utilização dos índices

```sql
SELECT
    relname AS tabela,
    indexrelname AS indice,
    idx_scan AS utilizacoes,
    idx_tup_read AS entradas_lidas,
    idx_tup_fetch AS tuplas_recuperadas
FROM pg_stat_user_indexes
ORDER BY idx_scan DESC;
```

## 22.6. Identificar tabelas com muitas varreduras sequenciais

```sql
SELECT
    relname,
    seq_scan,
    seq_tup_read,
    idx_scan,
    n_live_tup
FROM pg_stat_user_tables
ORDER BY seq_tup_read DESC;
```

Esses contadores representam estatísticas acumuladas. Considere o volume de dados e o período desde a última reinicialização das estatísticas.

### Desafio

Investigue se a busca de matrículas por estudante e período utiliza algum índice.

```bash
edudb classroom <<'SQL'
EXPLAIN (ANALYZE, BUFFERS)
SELECT
    id,
    classroom_id,
    status
FROM enrollments
WHERE student_id = :aluno
  AND academic_period_id = :periodo
  AND status = 'ACTIVE';
SQL
```

Antes de propor um novo índice, verifique:

1. Volume da tabela.
2. Índices existentes.
3. Frequência da consulta.
4. Tempo de execução.
5. Quantidade de linhas examinadas.
6. Custo adicional de escrita.

---

# 23. Laboratório 19 — Monitoramento do PostgreSQL

## Nível

Avançado.

## Situação profissional

A aplicação está lenta e existem suspeitas de excesso de conexões ou transações bloqueadas.

## 23.1. Verificar conexões abertas

```sql
SELECT
    datname,
    usename,
    application_name,
    client_addr,
    state,
    backend_start
FROM pg_stat_activity
WHERE datname = current_database()
ORDER BY backend_start DESC;
```

## 23.2. Contar conexões por estado

```sql
SELECT
    state,
    COUNT(*) AS conexoes
FROM pg_stat_activity
WHERE datname = current_database()
GROUP BY state
ORDER BY conexoes DESC;
```

## 23.3. Identificar consultas em execução

```sql
SELECT
    pid,
    usename,
    NOW() - query_start AS duracao,
    state,
    LEFT(query, 300) AS consulta
FROM pg_stat_activity
WHERE datname = current_database()
  AND state = 'active'
  AND pid <> pg_backend_pid()
ORDER BY duracao DESC;
```

## 23.4. Encontrar transações abertas há muito tempo

```sql
SELECT
    pid,
    usename,
    state,
    NOW() - xact_start AS duracao,
    LEFT(query, 200) AS consulta
FROM pg_stat_activity
WHERE datname = current_database()
  AND xact_start IS NOT NULL
  AND xact_start < NOW() - INTERVAL '5 minutes'
ORDER BY xact_start;
```

## 23.5. Identificar processos bloqueados

```sql
SELECT
    pid,
    usename,
    state,
    wait_event_type,
    wait_event,
    pg_blocking_pids(pid) AS bloqueadores,
    LEFT(query, 200) AS consulta
FROM pg_stat_activity
WHERE datname = current_database()
  AND CARDINALITY(pg_blocking_pids(pid)) > 0;
```

## 23.6. Verificar o limite de conexões

```sql
SHOW max_connections;
```

## 23.7. Verificar o tamanho do banco atual

```sql
SELECT
    current_database() AS banco,
    pg_size_pretty(
        pg_database_size(current_database())
    ) AS tamanho;
```

### Conceitos importantes

- Connection pool.
- HikariCP.
- Transações.
- Locks.
- Bloqueios.
- Consultas demoradas.
- Consumo de recursos.

---

# 24. Laboratório 20 — Investigação completa de um incidente

## Nível

Avançado.

## Chamado recebido

> Uma estudante informa que realizou uma prova de Matemática,
> recebeu nota 9,0 após revisão e foi transferida de turma.
> Entretanto, a direção encontrou duas matrículas e suspeita
> de uma inconsistência no sistema.

Sua missão é investigar o problema sem alterar diretamente os bancos de dados.

## Etapa 1 — Identificar a estudante

Banco:

`student_db`

```bash
edudb student <<'SQL'
SELECT
    id,
    name,
    registration,
    status
FROM students
WHERE id = :aluno;
SQL
```

## Etapa 2 — Verificar as matrículas

Banco:

`classroom_db`

```bash
edudb classroom <<'SQL'
SELECT
    e.id,
    e.student_id,
    c.name,
    e.status,
    e.enrollment_date,
    e.status_changed_at
FROM enrollments e
JOIN classrooms c
    ON c.id = e.classroom_id
WHERE e.student_id = :aluno
  AND e.academic_period_id = :periodo
ORDER BY e.enrollment_date, e.id;
SQL
```

## Etapa 3 — Verificar a avaliação

Banco:

`activity_db`

```bash
edudb activity <<'SQL'
SELECT
    id,
    title,
    classroom_id,
    subject_id,
    max_score,
    due_date,
    status
FROM activities
WHERE id = :atividade;
SQL
```

## Etapa 4 — Verificar a nota

Banco:

`grade_db`

```bash
edudb grade <<'SQL'
SELECT
    id,
    student_id,
    activity_id,
    score,
    status
FROM grades
WHERE student_id = :aluno
  AND activity_id = :atividade;
SQL
```

## Etapa 5 — Verificar o histórico de alterações

```bash
edudb grade <<'SQL'
SELECT
    previous_score,
    new_score,
    change_reason,
    changed_at
FROM grade_history
WHERE grade_id = :nota
ORDER BY changed_at, id;
SQL
```

## Etapa 6 — Verificar o boletim

```bash
curl -sS \
  "$GRADE_API/report-cards/student/$STUDENT_ID?academicPeriodId=$PERIOD_ID&publishedOnly=true" | jq
```

## Etapa 7 — Elaborar diagnóstico

Preencha o relatório abaixo com os resultados efetivamente encontrados.

| Verificação | Resultado |
|---|---|
| Estudante localizada | |
| Matrículas encontradas | |
| Matrículas ativas | |
| Matrículas transferidas | |
| Avaliação localizada | |
| Nota original | |
| Nota atual | |
| Motivo da alteração | |
| Nota publicada | |
| Resultado no boletim | |
| Inconsistência identificada | |

### Diagnóstico esperado para o cenário criado

Se todos os exercícios anteriores foram concluídos com sucesso, espera-se encontrar:

- Uma estudante cadastrada.
- Uma matrícula transferida.
- Uma matrícula ativa.
- Uma avaliação publicada.
- Uma nota inicialmente igual a 8,50.
- Uma alteração para 9,00.
- Um evento de histórico relacionado à revisão.
- Preservação dos dados acadêmicos anteriores.

A presença de duas matrículas históricas é compatível com a transferência realizada.

---

# 25. Desafios profissionais sem resolução

Resolva os exercícios a seguir sem consultar as respostas anteriores.

## Desafio 01 — Cadastros incompletos

A secretaria precisa de uma relação de estudantes sem número de registro escolar.

Retorne:

- ID.
- Nome.
- Série.
- Turma informada no cadastro.

## Desafio 02 — Matrículas duplicadas

Descubra se existem estudantes com mais de uma matrícula ativa no mesmo período acadêmico.

Retorne também os IDs das turmas envolvidas.

## Desafio 03 — Turmas vazias

Liste todas as turmas de um período que não possuem estudantes ativos.

Utilize LEFT JOIN.

## Desafio 04 — Ocupação das turmas

Produza um relatório contendo:

- Turma.
- Capacidade.
- Estudantes matriculados.
- Vagas restantes.
- Percentual de ocupação.

Ordene da turma mais ocupada para a menos ocupada.

## Desafio 05 — Notas suspeitas

Localize notas negativas ou superiores ao valor máximo da avaliação.

## Desafio 06 — Histórico de alterações

Descubra quais notas tiveram mais de duas alterações de pontuação.

## Desafio 07 — Resultados pendentes

Identifique estudantes com matrícula ativa que não possuem nota atribuída em uma determinada atividade.

## Desafio 08 — Transferências

Descubra quantos estudantes foram transferidos em cada período acadêmico.

## Desafio 09 — Avaliações atrasadas

Liste avaliações publicadas cuja data de entrega já passou.

Mostre a quantidade de dias decorridos desde o prazo.

## Desafio 10 — Média ponderada

Calcule a média ponderada de cada estudante por disciplina, considerando atividades publicadas na mesma escala.

## Desafio 11 — Diagnóstico de dependência

Interrompa temporariamente o student-service no ambiente local e descubra quais funcionalidades do classroom-service permanecem disponíveis.

## Desafio 12 — Investigação de desempenho

Escolha uma consulta de matrículas e execute EXPLAIN ANALYZE.

Identifique:

- Tipo de varredura.
- Índices utilizados.
- Tempo de execução.
- Quantidade de linhas retornadas.
- Quantidade de registros descartados pelos filtros, quando informada.

## Desafio 13 — Última alteração de cada nota

Utilize uma função de janela ou DISTINCT ON para retornar somente a alteração mais recente de cada nota.

## Desafio 14 — Conferência de consistência

Compare os valores de max_score registrados no activity-service com os valores de activity_max_score armazenados no grade-service.

Investigue possíveis divergências considerando a existência de cópias históricas dos dados.

## Desafio 15 — Relatório de incidente

Escolha uma inconsistência encontrada durante o laboratório e produza um relatório técnico contendo:

- Descrição do problema.
- Serviços envolvidos.
- Consultas realizadas.
- Evidências.
- Resultado esperado.
- Resultado encontrado.
- Hipótese de causa.
- Recomendação de correção.

---

# 26. Guia rápido de comandos utilizados no dia a dia

## API REST

### GET

```bash
curl -sS "$STUDENT_API/students" | jq
```

### GET com cabeçalhos

```bash
curl -i "$STUDENT_API/students"
```

### POST

```bash
curl -X POST \
  "$STUDENT_API/students" \
  -H "Content-Type: application/json" \
  -d '{"name":"Estudante Teste"}'
```

### PUT

```bash
curl -X PUT \
  "$GRADE_API/grades/$GRADE_ID" \
  -H "Content-Type: application/json" \
  -d '{
    "score": 8.5,
    "status": "PUBLISHED",
    "reason": "Revisao"
  }'
```

### PATCH

```bash
curl -X PATCH \
  "$ACTIVITY_API/activities/$ACTIVITY_ID/status" \
  -H "Content-Type: application/json" \
  -d '{"status":"PUBLISHED"}'
```

### Verificar apenas o código HTTP

```bash
curl -sS \
  -o /dev/null \
  -w "%{http_code}\n" \
  "$STUDENT_API/students"
```

### Medir tempo de resposta

```bash
curl -sS \
  -o /dev/null \
  -w "Tempo total: %{time_total}s\n" \
  "$STUDENT_API/students"
```

### Salvar resposta JSON

```bash
curl -sS \
  "$STUDENT_API/students/$STUDENT_ID" \
  -o estudante-lab.json
```

### Selecionar campos com jq

```bash
curl -sS \
  "$STUDENT_API/students" |
  jq '.[] | {id, name}'
```

### Contar elementos de uma lista JSON

```bash
curl -sS \
  "$STUDENT_API/students" |
  jq 'length'
```

## Docker

### Listar contêineres

```bash
docker compose ps
```

### Consultar logs

```bash
docker compose logs student-db
```

### Acompanhar logs

```bash
docker compose logs -f classroom-db
```

### Verificar consumo de recursos

```bash
docker stats
```

### Verificar consumo em uma única amostra

```bash
docker stats --no-stream
```

## PostgreSQL

### Listar bancos

```sql
SELECT datname
FROM pg_database;
```

### Descobrir banco atual

```sql
SELECT current_database();
```

### Descobrir usuário atual

```sql
SELECT current_user;
```

### Descobrir versão

```sql
SELECT version();
```

### Descobrir data e hora do servidor

```sql
SELECT NOW();
```

### Listar tabelas no psql

```text
\dt
```

### Inspecionar uma tabela no psql

```text
\d students
```

### Inspecionar índices no psql

```text
\di
```

### Ativar medição de tempo no psql

```text
\timing on
```

### Sair do psql

```text
\q
```

---

# 27. Checklist de aprendizagem

## APIs REST

- [ ] Consigo realizar requisições GET.
- [ ] Consigo criar registros com POST.
- [ ] Consigo atualizar registros com PUT.
- [ ] Consigo executar operações PATCH.
- [ ] Consigo interpretar códigos HTTP.
- [ ] Consigo utilizar jq para filtrar respostas.
- [ ] Consigo capturar IDs automaticamente.
- [ ] Consigo medir o tempo de resposta de uma API.

## PostgreSQL

- [ ] Consigo descobrir as tabelas existentes.
- [ ] Consigo descobrir a estrutura de uma tabela.
- [ ] Consigo utilizar WHERE.
- [ ] Consigo utilizar ILIKE.
- [ ] Consigo utilizar ORDER BY e LIMIT.
- [ ] Consigo utilizar COUNT e SUM.
- [ ] Consigo utilizar GROUP BY.
- [ ] Consigo utilizar HAVING.
- [ ] Consigo utilizar INNER JOIN.
- [ ] Consigo utilizar LEFT JOIN.
- [ ] Consigo utilizar CASE.
- [ ] Consigo utilizar FILTER.
- [ ] Consigo tratar valores NULL.
- [ ] Consigo utilizar funções de janela.
- [ ] Consigo interpretar EXPLAIN ANALYZE.

## Investigação de sistemas

- [ ] Consigo identificar registros duplicados.
- [ ] Consigo verificar se uma requisição alterou o banco.
- [ ] Consigo investigar divergências entre API e banco.
- [ ] Consigo seguir um identificador entre microsserviços.
- [ ] Consigo investigar alterações de notas.
- [ ] Consigo verificar dependências indisponíveis.
- [ ] Consigo investigar consultas demoradas.
- [ ] Consigo identificar conexões bloqueadas.
- [ ] Consigo elaborar um diagnóstico técnico.

---

# 28. Rotina recomendada de treinamento

| Dia | Conteúdo | Laboratórios |
|---|---|---|
| 01 | Ambiente, curl e inspeção do banco | 01 e 02 |
| 02 | Cadastro e validação de estudantes | 03 e 04 |
| 03 | Turmas e períodos acadêmicos | 05 e 06 |
| 04 | Matrículas e duplicidades | 07 e 08 |
| 05 | JOINs e capacidade das turmas | 09 |
| 06 | Atividades e notas | 10 e 11 |
| 07 | Estatísticas e médias | 12 |
| 08 | Histórico e boletim | 13 e 14 |
| 09 | Cruzamento entre bancos e transferências | 15 e 16 |
| 10 | Falhas de microsserviços | 17 |
| 11 | Desempenho e monitoramento | 18 e 19 |
| 12 | Investigação completa de incidente | 20 |
| 13 | Desafios profissionais | 01 a 08 |
| 14 | Desafios profissionais | 09 a 15 |

---

# 29. Referências do projeto

- [Repositório EduTrack](https://github.com/telicoscience/EduTrack-Microservices)
- [Documentação dos endpoints](https://github.com/telicoscience/EduTrack-Microservices/blob/main/docs/endpoints.md)
- [Domínio acadêmico](https://github.com/telicoscience/EduTrack-Microservices/blob/main/docs/academic-domain.md)
- [Docker Compose](https://github.com/telicoscience/EduTrack-Microservices/blob/main/docker-compose.yml)

## Swagger local

- [Student Service](http://localhost:8081/swagger-ui/index.html)
- [Classroom Service](http://localhost:8082/swagger-ui/index.html)
- [Activity Service](http://localhost:8083/swagger-ui/index.html)
- [Grade Service](http://localhost:8084/swagger-ui/index.html)

---

# 30. Orientações finais

Execute os exercícios em ambiente local de desenvolvimento.

Os registros fictícios permanecerão nos bancos após a conclusão do laboratório.

Evite executar comandos de alteração diretamente no banco durante as investigações. Utilize as APIs para modificar os dados e o SQL para verificar o comportamento da aplicação.

Antes de cada exercício:

1. Leia o problema.
2. Identifique o serviço responsável.
3. Identifique o banco de dados correspondente.
4. Tente escrever a consulta sem consultar a resolução.
5. Execute a consulta.
6. Compare o resultado com a API.
7. Explique o comportamento observado.
8. Investigue possíveis divergências.

O objetivo final é conseguir receber um chamado técnico, localizar os dados envolvidos, reproduzir o problema e apresentar um diagnóstico fundamentado em evidências.
