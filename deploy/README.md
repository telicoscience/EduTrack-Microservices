# HTTPS-Ready Deployment & Complete Dockerization Guide

EduTrack Microservices provides two Docker Compose files:

| File | Purpose |
| --- | --- |
| `docker-compose.yml` | Local development infrastructure only (6 PostgreSQL 16 databases + RabbitMQ) — pair with `./scripts/edutrack.sh start` |
| `docker-compose.full.yml` | Complete hardened containerized stack: 6 DBs + RabbitMQ + all 7 Spring Boot services (`api-gateway` on `:8080`, JVM heap caps, healthchecks, log rotation) + Nginx `frontend` (`:8089`) + optional `https` TLS edge profile |
| `docker-compose.demo.yml` | Consolidated public demo stack for `demo.edutrack.telicooliveira.com.br` (1 PostgreSQL 16 hosting 6 logical DBs, zero public DB/RabbitMQ/service ports, hardened `deploy/nginx/edutrack-demo-https.conf` with rate limiting & admin-path blocking) |

---

## 1. Run the Complete Containerized Stack (HTTP)

```bash
cp .env.example .env
# Edit .env with strong passwords and a 32+ byte APP_JWT_SECRET
docker compose -f docker-compose.full.yml up --build -d
```

- **EduTrack Web (via Nginx → API Gateway)**: `http://localhost:8089`
- **Unified API Gateway**: `http://localhost:8080/api/...` (`http://localhost:8080/gateway/health`)
- **RabbitMQ Management**: `http://localhost:15672`

---

## 2. Enable HTTPS / TLS Edge Termination

`api-gateway` runs with `server.forward-headers-strategy=framework` and emits `Strict-Transport-Security` (HSTS) whenever `X-Forwarded-Proto: https` or `APP_HTTPS_HSTS_ENABLED=true` is set.

### Local self-signed certificate (testing only)

```bash
mkdir -p deploy/certs
openssl req -x509 -nodes -days 365 -newkey rsa:2048 \
  -keyout deploy/certs/privkey.pem \
  -out deploy/certs/fullchain.pem \
  -subj "/CN=localhost"
```

Then start with the `https` profile:

```bash
APP_HTTPS_HSTS_ENABLED=true \
APP_CORS_ALLOWED_ORIGINS=https://localhost \
docker compose -f docker-compose.full.yml --profile https up --build -d
```

> **Security note**: `deploy/certs/` is ignored by Git (`.gitignore`). Never commit TLS private keys or production `.env` secrets.

### Production checklist (Let's Encrypt / cloud load balancer)
1. Replace `APP_JWT_SECRET`, `POSTGRES_PASSWORD`, and `RABBITMQ_PASSWORD` with high-entropy secrets from a vault/secret manager.
2. Mount Let's Encrypt certificates (`fullchain.pem` / `privkey.pem`) or terminate TLS at your cloud load balancer forwarding `X-Forwarded-Proto: https` to `api-gateway:8080`.
3. Restrict `APP_CORS_ALLOWED_ORIGINS` to your exact HTTPS origins (e.g. `https://edutrack.school.edu.br`).
4. Keep PostgreSQL (`5432`) and RabbitMQ (`5672`/`15672`) on private internal networks only.

---

## 3. Environment Profiles (`local`, `test`, `staging`, `prod`)

Every Spring Boot microservice ships explicit `application-staging.properties` and `application-prod.properties` profiles:

| Profile | SQL Logging | Demo Accounts Seeder | `APP_JWT_SECRET` | CORS / HTTPS |
| --- | --- | --- | --- | --- |
| `default` / `local` | Enabled | Enabled (`true`) | Dev fallback allowed | `localhost` origins, HTTP allowed |
| `test` | Disabled | Disabled | Test secret | H2 in-memory isolated test DB |
| `staging` | Disabled (`show-sql=false`) | Opt-in (`false` by default) | External 32+ byte secret required (fail-fast) | Explicit `APP_CORS_ALLOWED_ORIGINS`, HSTS enabled |
| `prod` | Disabled (`show-sql=false`) | **Hard-blocked (`false`)** | External 32+ byte secret required (fail-fast) | Explicit `https://` `APP_CORS_ALLOWED_ORIGINS` only (no `localhost` or `*`), HSTS enforced |

### Stripping demo credentials from production Web & Mobile builds

```bash
# EduTrack Web production build (0 occurrences of demo passwords in frontend/dist/)
(cd frontend && VITE_ENABLE_DEMO_ACCOUNTS=false npm run build)

# Boletim+ Mobile production export
(cd mobile && EXPO_PUBLIC_ENABLE_DEMO_ACCOUNTS=false npm run export:web)
```
