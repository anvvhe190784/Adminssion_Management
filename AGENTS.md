# AGENTS.md — 06_Admission_Management Engineering & Production-Readiness Standards

This document is the canonical architecture, implementation, DevOps, and audit standard for the **06_Admission_Management** (Admission Management System) Microservices project. All code generation, refactoring, configuration, and audits in this repository must follow these rules strictly.

---

## 1. Project Overview & Microservices Decomposition

**Business Flow:**
1. Applicant creates and submits an admission application for a chosen program.
2. `document-service` validates the required document checklist (simulated).
3. `review-service` evaluates the application and updates admission status.
4. `notification-service` sends notifications for missing documents and final results.

**Domain Services (Database-per-Service — PostgreSQL):**
| Service | Responsibility |
| :--- | :--- |
| `applicant-service` | Applicant accounts, authentication/identity, and simulated applicant profiles |
| `program-service` | Majors/programs and admission quotas |
| `application-service` | Create, update, and submit admission applications |
| `document-service` | Required document checklists and verification status |
| `review-service` | Application evaluation workflow and admission status transitions |
| `notification-service` | Notifications for missing documents and admission outcomes |

**Platform Services:**
| Service | Responsibility |
| :--- | :--- |
| `eureka-server` | Service registry, discovery, health checks, and client-side load balancing |
| `config-server` | Centralized externalized configuration backed by Git (no committed secrets) |
| `api-gateway` | Spring Cloud Gateway — dynamic routing, JWT validation, header sanitization, `Correlation ID`, rate limiting |

**Target Tech Stack:**
- **Backend:** Java 21, Spring Boot 3.x, Gradle
- **Database:** PostgreSQL (strict database/schema isolation per service; Flyway migrations)
- **Messaging & Cache:** Apache Kafka (event-driven async), Redis (cache, Pub/Sub, distributed locks, JWT blacklist)
- **Resilience:** Resilience4j (Circuit Breaker, Fallback, Retry, Rate Limiter, TimeLimiter)
- **Gateway / Proxy:** Spring Cloud Gateway (and/or Nginx reverse proxy in VPS deployment)
- **Security:** Spring Security, JWT (Access + Refresh tokens), Trivy image scanning, GitHub Secrets / env vars
- **Containers & CI/CD:** Docker (multi-stage, non-root), Docker Compose, GitHub Actions, GitHub Container Registry (GHCR)
- **Observability:** Spring Boot Actuator, Prometheus, Grafana, Fluent Bit + Elasticsearch + Kibana (EFK)
- **Testing:** JUnit 5, Mockito, Testcontainers (where appropriate), Postman

---

## 2. Mandatory Spring Boot Microservices Curriculum Rules

Derived from Sessions 02, 04, 05, 07, 08, 10, 11, 13, and 14:

- **Session 02 — Microservice Design:** Enforce `Controller -> Service -> Repository` layering. Use isolated DB/schema per service (never query another service's database). Expose DTOs/Records only (never Entities). Provide a consistent Global Exception Handler.
- **Session 04 — Service Registry (Eureka):** Register all services with Eureka Server. Enable health checks and resolve internal service calls via service discovery + client-side load balancing (no hardcoded IP/ports).
- **Session 05 — API Gateway:** Route all external traffic through Spring Cloud Gateway. Implement Pre/Post filters for dynamic URL routing, stripping untrusted inbound `X-User-*` headers, attaching `Correlation ID`, and centralizing JWT validation.
- **Session 07 — Externalized Config & Sync Calls:** Separate configuration from code via Spring Cloud Config Server (Git-backed) and environment variables with auto-refresh where safe. Configure strict timeouts on synchronous inter-service calls (`OpenFeign` / `RestClient`).
- **Session 08 — Fault Tolerance (Resilience4j):** Protect inter-service calls with Circuit Breaker + Fallback, bounded Retry, Rate Limiter, and Timeout so downstream failures degrade gracefully without cascading.
- **Session 10 — Kafka Event-Driven Messaging:** Model domain events via Kafka topics and partitions (running on Docker). Configure reliable producers and resilient consumers for async admission workflows.
- **Session 11 — Redis:** Use Redis for (1) read-path caching with explicit TTL and invalidation, (2) Pub/Sub where cross-instance messaging is needed, and (3) distributed locks with ownership tokens and safe release.
- **Session 13 — JWT Authentication:** Configure Spring Security for Identity/Applicant authentication. Issue signed JWTs and validate tokens at the API Gateway before routing to downstream services.
- **Session 14 — Refresh Token, RBAC & Revocation:** Separate Access Tokens (short-lived) and Refresh Tokens (`type: ACCESS` vs `type: REFRESH`). Implement token refresh endpoints, enforce Role/Permission authorization inside each downstream service (defense in depth), and revoke/blacklist tokens in Redis on logout or password reset.

---

## 3. Six-Pillar Production-Readiness & Resilience Standards

### Pillar 1: Architecture, Layering & Communication
- Zero circular dependencies; controllers never call repositories directly.
- Never return or publish JPA/database Entities from controllers or Kafka events — always map to independent DTOs or Java Records (prevents entity leakage and `LazyInitializationException`).
- Every HTTP/OpenFeign/RestClient call must define explicit connect timeout and read timeout.
- Wrap downstream calls with Resilience4j Circuit Breaker and Fallback / graceful degradation.
- If frontend code is present: choose appropriate rendering (SSR/SSG/CSR) and never expose backend secrets via client-bundled prefixes (`VITE_`, `NEXT_PUBLIC_`).

### Pillar 2: Data Integrity & Concurrency
- Wrap all multi-table writes in `@Transactional`.
- **No Remote I/O inside `@Transactional`:** Never execute HTTP/Feign calls, send Email/SMS, or publish Kafka messages inside an open DB transaction (prevents HikariCP pool exhaustion).
- Guard sensitive mutations (quota decrements, status approvals, duplicate submissions) with optimistic locking (`@Version`), pessimistic locking (`SELECT FOR UPDATE`), or atomic conditional updates.
- When using Redis Distributed Locks: set explicit TTL, use unique ownership tokens, release atomically via Lua script, and backstop with DB unique constraints or status guards.
- **Dual-Write Prevention:** Use Transactional Outbox Pattern or `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` so rolled-back DB writes never emit phantom Kafka events.
- **State Machine Integrity:** Define valid application status transitions explicitly. Include scheduled cleaners for stuck intermediate states and a safe cancellation path during active processing.

### Pillar 3: Performance, Database & Caching
- Maintain 1-to-1 parity between Flyway DDL migrations and JPA Entities (names, types, nullability, constraints).
- Index columns frequently used in `WHERE`, `JOIN`, and `ORDER BY` (`status`, foreign keys, `created_at`, etc.); avoid redundant indexes overlapping `UNIQUE` constraints.
- Eliminate N+1 queries (use `JOIN FETCH`, `@EntityGraph`, or batching). Never load unbounded datasets into RAM — enforce `Pageable` with a capped maximum `pageSize`.
- Right-size HikariCP and Redis connection pools relative to PostgreSQL `max_connections` across all running microservices.
- Cache hot read paths (e.g., program catalog/quotas) in Redis with invalidation on writes; mitigate Cache Stampede and Cache Penetration where relevant.

### Pillar 4: Security & Access Control
- Enforce JWT claim separation (`type: ACCESS` vs `type: REFRESH`); reject refresh tokens on resource endpoints.
- Support immediate logout / password-reset revocation via Redis blacklist.
- Enforce RBAC annotations/middleware on every sensitive endpoint; strictly block client self-registration with privileged roles (`ADMIN`, `REVIEWER`).
- **BOLA / IDOR Prevention:** Every endpoint accepting resource IDs (GET, PUT, PATCH, DELETE) must verify ownership against `currentUserId` (or authorized role) before reading or mutating.
- Validate all request DTOs with Jakarta Bean Validation (`@Valid`, format regex, bounds).
- Prevent SQL injection (parameterized queries only), XSS, and header spoofing (API Gateway must strip inbound `X-User-*` headers from untrusted clients).
- Restrict CORS to trusted origins (no wildcard `*` in production); apply security headers and rate limiting on sensitive endpoints (login, registration, application submission).
- Verify HMAC-SHA256 signatures on external webhooks if any exist.
- Zero hardcoded secrets in source or Git history; never leak password hashes or PII (national ID, private phone/address) in API responses or logs.

### Pillar 5: Resilience & Asynchronous Processing
- Enforce **idempotency** on critical endpoints (especially application submission) and Kafka consumers using `Idempotency-Key` headers and/or DB unique constraints.
- Never swallow exceptions in Kafka consumers/workers without rethrowing or handling explicitly.
- Configure bounded retry with exponential backoff and a **Dead Letter Topic (DLT / DLQ)** for poison messages.
- Bound consumer concurrency and prefetch/poll sizes to avoid RAM exhaustion.

### Pillar 6: Operations, Background Tasks & Observability
- Run scheduled cleanup jobs under a distributed lock (`ShedLock` or Redis Lock) to prevent duplicate execution across replicas.
- Enable `server.shutdown: graceful` with an explicit shutdown timeout so in-flight requests drain cleanly.
- Expose Spring Boot Actuator `/health` verifying real connectivity to PostgreSQL, Redis, and Kafka (plus Prometheus metrics endpoint).
- Implement a Global Exception Handler returning standardized RFC 7807 / JSON error payloads with stack traces suppressed in production.
- Emit structured JSON logs containing `timestamp`, `service`, `level`, and `Correlation ID` (propagated from Gateway into MDC) with PII masked/redacted.

---

## 4. DevOps Pipeline, Deliverables & Demo Checklist

**Mandatory DevOps Tasks:**
- **Source Control:** Feature branch, Pull Request, code review, clear commit conventions, comprehensive `README.md`.
- **CI (GitHub Actions on PR & main push):** Gradle build, unit + integration tests, code quality checks, Docker image build, Trivy vulnerability scan, uploaded test artifacts.
- **CD (GitHub Actions):** Immutable image tags (`commit SHA` or `semver`, never `latest` only), push to GHCR, automated secure deploy to Linux server, post-deploy health check & smoke test, and automated/scripted rollback.
- **Container Hardening:** Multi-stage Dockerfiles, non-root runtime user, Docker Compose defining networks, volumes, healthchecks, restart policies, env-injected secrets, and resource limits.
- **Monitoring & Logging:** Prometheus scraping all services + infra; Grafana overview & per-service dashboards (CPU, memory, JVM, RPS, latency, error rate, health) + at least 1 alert rule; Fluent Bit -> Elasticsearch -> Kibana centralizing logs searchable by `service`, `level`, and `Correlation ID`.

**6 Mandatory Defense Demo Scenarios:**
1. Open a PR triggering CI; intentionally break a test to prove CI blocks failing merges.
2. Merge to main -> build, immutable tag, push to GHCR, and auto-deploy to Linux server.
3. Send business requests and show real metrics changing on Grafana.
4. Trace a single request across services on Kibana using its `Correlation ID`.
5. Simulate a service outage -> trigger alert, diagnose via logs/metrics, and recover.
6. Deploy a controlled faulty version in demo environment and execute rollback.

**Rubric (100 points):**
- CD, deploy, smoke test & rollback: **15**
- Architecture & decomposition: **10** | Core features: **10** | Docker & Compose: **10** | CI Pipeline: **10** | Monitoring: **10** | Logging: **10** | Testing, Security & Resilience: **10** | Demo & defense: **10**
- Documentation: **5**

*(Optional extensions: Kubernetes + HPA/Ingress, OpenTelemetry + Jaeger/Tempo, GitOps with Argo CD, k6/JMeter load tests, SBOM & image signing.)*

---

## 5. Production-Readiness Audit Protocol

Whenever asked to audit the codebase, follow this protocol strictly:

- **Evidence Rule:** Zero speculation. Every finding must cite actual repository file paths, class/function names, line numbers, or config keys.
- **Allowed Statuses (exact):**
  - `IMPLEMENTED - STANDARD` (VN report: `[ĐÃ CÓ - CHUẨN]`)
  - `PARTIAL - NEEDS FIX` (VN report: `[MỘT PHẦN - CẦN VÁ LỖI]`)
  - `MISSING - AT RISK` (VN report: `[CHƯA CÓ - RỦI RO]`)
  - `NOT APPLICABLE - N/A` (VN report: `[KHÔNG ÁP DỤNG - N/A]`)
- **Phase 0 (Run First):** Inspect root configs (`build.gradle`, `pom.xml`, `package.json`, `docker-compose.yml`, config dirs) to compile the System Profile (Architectural Style, Business Domain, Tech Stack) and enable/skip adaptive modules (Multi-tenant isolation, File/OOM streaming, WebSocket/SSE leaks, Serverless cold starts).
- **3-Section Vietnamese Output Format:**
  1. **Hồ sơ Hệ thống (System Profile)** — Phase 0 findings & activated/skipped modules.
  2. **Báo cáo Chi tiết theo 6 Trụ cột** — Status, codebase evidence (`path:line`), and concrete production failure scenario per item.
  3. **Bảng Ma trận Tổng hợp Rủi ro (Risk Matrix Table)** — `| Hạng mục | Trạng thái | Vị trí (File:Line) | Mức độ (Critical / High / Medium / Low) | Giải pháp ngắn gọn |`.
