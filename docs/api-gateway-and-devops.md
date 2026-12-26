# API Gateway, Dockerização Completa e DevOps — EduTrack Microservices (Sprint 12)

Este documento descreve o **`api-gateway`** (`:8080`, Spring Cloud Gateway Server WebMVC), o roteamento unificado `/api/*`, o endurecimento de borda pronto para HTTPS/TLS, a dockerização completa (`docker-compose.full.yml`) e o pipeline de CI em GitHub Actions (`.github/workflows/ci.yml`).

---

## 1. Arquitetura de Borda (`api-gateway`, porta `8080`)

```mermaid
flowchart LR
    WEB["EduTrack Web (:5173 / Nginx :8089)"] --> GW["api-gateway (:8080)<br/>Spring Cloud Gateway WebMVC<br/>CORS + Security Headers + X-Correlation-Id"]
    MOB["Boletim+ Mobile (:8088 / Expo Go)"] --> GW
    HTTPS["Nginx TLS Edge (:443, opcional)<br/>TLS 1.2/1.3 + HSTS + X-Forwarded-Proto"] --> GW

    GW -- "/api/auth/** -> /auth/**" --> ID["identity-service (:8085)"]
    GW -- "/api/students/**, /api/guardians/**, /api/guardian-relationships/**" --> ST["student-service (:8081)"]
    GW -- "/api/classrooms/**, /api/subjects/**, /api/academic-periods/**, /api/teachers/**, /api/teaching-assignments/**, /api/enrollments/**" --> CL["classroom-service (:8082)"]
    GW -- "/api/activities/**" --> AC["activity-service (:8083)"]
    GW -- "/api/grades/**, /api/grading-policies/**, /api/report-cards/**" --> GR["grade-service (:8084)"]
    GW -- "/api/notifications/**" --> NT["notification-service (:8086)"]
```

### Tabela de rotas unificadas

| Prefixo no Gateway (`:8080`) | Prefixo encaminhado (strip `/api`) | Serviço destino |
| --- | --- | --- |
| `/api/auth/**` | `/auth/**` | `identity-service` (`:8085`) |
| `/api/students/**`, `/api/guardians/**`, `/api/guardian-relationships/**` | `/students/**`, `/guardians/**`, `/guardian-relationships/**` | `student-service` (`:8081`) |
| `/api/classrooms/**`, `/api/subjects/**`, `/api/academic-periods/**`, `/api/teachers/**`, `/api/teaching-assignments/**`, `/api/enrollments/**` | mesmos caminhos sem `/api` | `classroom-service` (`:8082`) |
| `/api/activities/**` | `/activities/**` | `activity-service` (`:8083`) |
| `/api/grades/**`, `/api/grading-policies/**`, `/api/report-cards/**` | `/grades/**`, `/grading-policies/**`, `/report-cards/**` | `grade-service` (`:8084`) |
| `/api/notifications/**` | `/notifications/**` | `notification-service` (`:8086`) |
| `/gateway/health`, `/gateway/routes`, `/actuator/health` | tratados pelo próprio gateway | `api-gateway` (`:8080`) |

---

## 2. Segurança de Borda e Defesa em Profundidade

- **Propagação transparente de JWT (`Authorization: Bearer <token>`)**: o gateway encaminha o token sem remover a validação individual de cada microsserviço (defesa em profundidade — nenhum serviço de domínio confia cegamente na borda).
- **Cabeçalhos de segurança (`CorrelationAndSecurityHeadersFilter`)**:
  - `X-Correlation-Id` (propaga o ID recebido ou gera UUID v4)
  - `X-Content-Type-Options: nosniff`
  - `X-Frame-Options: DENY`
  - `Referrer-Policy: no-referrer`
  - `Strict-Transport-Security` (HSTS) automaticamente ativado quando `X-Forwarded-Proto: https` ou `APP_HTTPS_HSTS_ENABLED=true`.
- **Resiliência (`503 Service Unavailable`)**: se um serviço destino estiver fora do ar, o gateway devolve um JSON estruturado HTTP `503` informando o nome do serviço indisponível em vez de um erro genérico `500`.
- **CORS centralizado**: configurável via `APP_CORS_ALLOWED_ORIGINS` (padrão: `http://localhost:5173,http://localhost:8088,http://127.0.0.1:8088`).

---

## 3. Clientes conectados ao Gateway

- **EduTrack Web (`frontend/`)**: defina `VITE_API_GATEWAY_URL=http://localhost:8080/api` (ou `/api` atrás do Nginx em Docker) para rotear todas as chamadas pelo gateway. Sem a variável, o modo de desenvolvimento local direto (`8081–8086`) continua funcionando sem alterações.
- **Boletim+ Mobile (`mobile/`)**: defina `EXPO_PUBLIC_API_GATEWAY_URL=http://<host>:8080/api` ou use `setGatewayUrl(...)` em `mobile/src/api/config.js`.
- **Orquestrador local (`scripts/edutrack.sh`)**: `./scripts/edutrack.sh start` agora inicia todos os **7 microsserviços** (incluindo `api-gateway` na `:8080`) + EduTrack Web + Boletim+ Mobile com um único comando.

---

## 4. Dockerização Completa, HTTPS e CI (GitHub Actions)

- **Dockerfiles multi-stage** (Eclipse Temurin 21 JDK build → JRE Alpine não-root) adicionados nos 7 microsserviços Java e no `frontend/` (Node 22 → Nginx 1.27 SPA + proxy `/api/`).
- **`docker-compose.full.yml`**: stack 100% containerizada com healthchecks de banco e RabbitMQ, mantendo `docker-compose.yml` enxuto para dev local.
- **HTTPS-ready (`deploy/nginx/edutrack-https.conf` + `deploy/README.md`)**: redirecionamento HTTP → HTTPS, TLS 1.2/1.3, HSTS e encaminhamento `X-Forwarded-Proto: https` (perfil `--profile https`).
- **GitHub Actions (`.github/workflows/ci.yml`)**: executa automaticamente a matriz de testes dos **7 microsserviços Java 21**, lint/test/build do **EduTrack Web**, testes do **Boletim+ Mobile**, validação sintática de `scripts/edutrack.sh` e `docker compose config` em pushes e Pull Requests.
