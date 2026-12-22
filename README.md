# 06_Admission_Management — Admission Management Microservices & DevOps Platform

Production-grade **Java 21 + Spring Boot 3.5.3 + Spring Cloud 2025.0.0** microservices monorepo implementing an Admission Management System with full **CI/CD (GitHub Actions, Trivy, GHCR)**, **Docker Compose**, **Prometheus + Grafana**, **EFK Centralized Logging**, and **automated smoke-test & rollback**.

---

## 1. System Architecture

```mermaid
flowchart LR
    Client["Client / Postman"] --> Nginx["Nginx Reverse Proxy (:80)"]
    Nginx --> GW["API Gateway (:8080)<br/>JWT + Redis Blacklist + RateLimit + CB"]

    GW --> Eureka["Eureka Server (:8761)"]
    GW --> Config["Config Server (:8888)"]

    GW --> App["applicant-service (:8081)"]
    GW --> Prog["program-service (:8082)"]
    GW --> Appl["application-service (:8083)"]
    GW --> Doc["document-service (:8084)"]
    GW --> Rev["review-service (:8085)"]
    GW --> Noti["notification-service (:8086)"]

    App --> PG[("PostgreSQL 16<br/>6 Isolated Databases")]
    Prog --> PG
    Appl --> PG
    Doc --> PG
    Rev --> PG
    Noti --> PG

    App --> Redis[("Redis 7<br/>Blacklist / Cache / Lock")]
    Prog --> Redis
    GW --> Redis

    Appl -- "Outbox -> Kafka" --> Kafka[["Apache Kafka 3.9 KRaft<br/>4 Topics + 4 DLT"]]
    Kafka --> Doc
    Doc -- "Outbox -> Kafka" --> Kafka
    Kafka --> Rev
    Rev -- "Outbox -> Kafka" --> Kafka
    Kafka --> Noti
    Kafka --> Appl

    Prom["Prometheus (:9090)"] -. "Scrape /actuator/prometheus" .-> GW
    Prom --> Graf["Grafana (:3000)"]
    FB["Fluent Bit"] --> ES["Elasticsearch (:9200)"] --> Kib["Kibana (:5601)"]
```

### Repository Structure (Monorepo)
A single Gradle multi-module monorepo was chosen to keep dependency versions synchronized (`Spring Boot 3.5.3`, `Spring Cloud 2025.0.0`), share thin contract DTOs in `common-lib` (zero JPA entities), and run one atomic CI/CD pipeline across all services.

| Module / Directory | Port | Database | Responsibility |
| :--- | :---: | :--- | :--- |
| `common-lib` | — | — | Shared Event Records, RFC 7807 `GlobalExceptionHandler`, `CorrelationIdFilter`, `JwtTokenValidator`, `CurrentUser` BOLA guard, `RedisDistributedLockService` |
| `eureka-server` | `8761` | — | Service Registry & client-side load balancing |
| `config-server` | `8888` | — | Centralized config (`native` `./config-repo` or `git` via `CONFIG_GIT_URI`) |
| `api-gateway` | `8080` | Redis | Dynamic routing, strip `X-User-*`, `X-Correlation-Id`, JWT + Redis blacklist check, Rate Limiter, Circuit Breaker + Fallback |
| `applicant-service` | `8081` | `applicant_db` | Auth (BCrypt(12), `ACCESS`/`REFRESH` JWT separation, rotation, Redis logout blacklist) & profile (BOLA) |
| `program-service` | `8082` | `program_db` | Programs & quotas (`@Cacheable` Redis, Redis distributed lock + Lua release + atomic SQL guard) |
| `application-service` | `8083` | `application_db` | Application lifecycle State Machine, `Idempotency-Key` + partial unique index, Resilience4j `RestClient`, Transactional Outbox, ShedLock jobs |
| `document-service` | `8084` | `document_db` | Kafka consumer (idempotent + backoff + DLT), required document checklist verification, Outbox |
| `review-service` | `8085` | `review_db` | Application evaluation & decision (conflict guard, Outbox) |
| `notification-service` | `8086` | `notification_db` | Kafka consumer persisting missing-document & final-result notifications (no PII logged) |

---

## 2. Quick Start (Local)

### Prerequisites
- **Java 21 LTS**
- **Docker & Docker Compose**
- No global Gradle installation required (uses `./gradlew` / `.\gradlew.bat`).

### Step 1: Build & Test Backend (10 Modules) & Frontend (React/Vite)
```bash
# Linux / macOS
./gradlew clean test build --no-daemon

# Windows PowerShell
.\gradlew.bat clean test build --no-daemon

# Frontend local dev (proxies /api -> http://localhost:8080)
cd frontend && npm install && npm run dev
```

### Step 2: Configure Environment Secrets
```bash
cp .env.example .env
# Edit .env with strong local values (never commit .env!)
```

### Step 3: Start Application + Observability Stack
```bash
# Core infrastructure + 9 microservices + Nginx
docker compose --env-file .env up -d --build

# Optional: Prometheus + Grafana + EFK Stack
docker compose --env-file .env -f docker-compose.yml -f infra/docker-compose.obs.yml up -d
```

### Step 4: Run Smoke Tests
```bash
./scripts/smoke-test.sh
```

### Access Endpoints
- **Nginx / API Gateway:** `http://localhost` (or `http://localhost:8080`)
- **Eureka Dashboard:** `http://127.0.0.1:8761`
- **Prometheus:** `http://127.0.0.1:9090`
- **Grafana:** `http://127.0.0.1:3000` (credentials from `.env`)
- **Kibana:** `http://127.0.0.1:5601`

Import [docs/postman/06_Admission_Management.postman_collection.json](docs/postman/06_Admission_Management.postman_collection.json) into Postman to run the full end-to-end API flow.

---

## 3. Six-Pillar Security & Resilience Alignment
1. **Architecture & Layering:** Strict `Controller -> Service -> Repository`, Java 21 Record DTOs only, zero Entity leakage, explicit `RestClient` timeouts (2s connect / 3s read), Resilience4j Circuit Breaker + Fallback.
2. **Data Integrity & Concurrency:** Zero HTTP/Kafka calls inside `@Transactional`, `@Version` optimistic locking, atomic conditional SQL quota updates, Redis distributed lock (TTL + UUID ownership token + Lua release), Transactional Outbox Pattern, explicit `ApplicationStatus` State Machine.
3. **Database & Caching:** Flyway SQL migrations (`ddl-auto: validate`, `open-in-view: false`), `TIMESTAMPTZ` / `TEXT` + `CHECK` / partial unique indexes / FK indexes, `Pageable` capped at `50`, right-sized HikariCP (`max=10`), Redis caching with eviction.
4. **Security & Access Control:** JWT `type: ACCESS` vs `REFRESH` separation, immediate Redis logout blacklist, hardcoded `APPLICANT` role on self-registration, BOLA/IDOR ownership guards on every ID endpoint, Gateway header stripping (`X-User-*`), restricted CORS, Rate Limiting, zero hardcoded secrets.
5. **Resilience & Async:** `Idempotency-Key` + DB unique constraints, `processed_events` deduplication on every Kafka consumer, exponential backoff retry (3 attempts) + **Dead Letter Topics (`*.dlt`)**, bounded consumer concurrency (`2`) and `max.poll.records` (`10`).
6. **Operations & Observability:** ShedLock JDBC distributed lock on all scheduled jobs, `server.shutdown: graceful`, Actuator `/health` & `/prometheus`, RFC 7807 `ProblemDetail` suppressing stack traces, structured JSON logs with `X-Correlation-Id` propagated into MDC.

---

## 4. CI/CD Pipeline & GitHub Secrets

- **CI** (`.github/workflows/ci.yml`): Triggers on PR and push to `main` — runs Gradle build/tests, builds all 9 multi-stage non-root Docker images, scans images with **Trivy** (`CRITICAL,HIGH`), and uploads test & scan artifacts.
- **CD** (`.github/workflows/cd.yml`): Pushes immutable tags (`sha-<7chars>` and `v0.1.0-<run>`) to **GHCR**, deploys over SSH via `scripts/deploy.sh`, runs `scripts/smoke-test.sh`, and automatically triggers `scripts/rollback.sh` on failure.

Configure these GitHub Repository Secrets to enable automated VPS deployment:
- `VPS_HOST`, `VPS_USER`, `VPS_SSH_KEY`, `VPS_DEPLOY_DIR`

Provision a fresh Ubuntu 22.04/24.04 VPS (Docker, non-root `deployer`, SSH hardening, UFW `22/80/443`, `/opt/admission-management`):
```bash
sudo bash scripts/setup-vps-ubuntu.sh
```

Integration tests use **Testcontainers PostgreSQL 16 + Flyway (`ddl-auto: validate`)** across all 6 domain services (`*IntegrationTest.java`), automatically running on Linux CI runners with Docker.

Manual rollback via CLI:
```bash
./scripts/rollback.sh sha-<previous_commit_sha>
```

---

## 5. 6 Mandatory Defense Demo Playbook
1. **PR CI Gate:** Create a feature branch, intentionally break a unit test, open a PR → confirm `.github/workflows/ci.yml` fails and blocks merge.
2. **Merge & Auto-Deploy:** Fix the test, merge to `main` → confirm `.github/workflows/cd.yml` pushes immutable `sha-*` tags to GHCR and deploys via `scripts/deploy.sh`.
3. **Live Grafana Metrics:** Send requests via Postman collection → show live RPS, CPU, JVM Heap, and HikariCP metrics changing on `Admission Management — Overview` & `Service Detail` dashboards.
4. **Correlation ID Tracing in Kibana:** Copy `X-Correlation-Id` (e.g. `demo-trace-001`) from Postman response headers → filter `correlationId: "demo-trace-001"` in Kibana to trace across Gateway, Application, Document, Review, and Notification services.
5. **Outage Simulation & Alerting:** Run `docker compose stop document-service` → observe `ServiceDown` alert firing in Prometheus after 1m → inspect logs/metrics → restore with `docker compose start document-service`.
6. **Faulty Version & Rollback:** Trigger CD workflow manually with `rollback_tag` (or run `./scripts/rollback.sh`) → confirm smoke test passes and service returns to healthy previous image tag.
