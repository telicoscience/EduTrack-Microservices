# HTTPS-Ready Deployment & Complete Dockerization Guide

EduTrack Microservices provides two Docker Compose files:

| File | Purpose |
| --- | --- |
| `docker-compose.yml` | Local development infrastructure only (6 PostgreSQL 16 databases + RabbitMQ) — pair with `./scripts/edutrack.sh start` |
| `docker-compose.full.yml` | Complete containerized stack: 6 DBs + RabbitMQ + all 7 Spring Boot services (`api-gateway` on `:8080`) + Nginx `frontend` (`:8089`) + optional `https` TLS edge profile |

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
