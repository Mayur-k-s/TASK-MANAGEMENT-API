# System Design Guide — JWT, nginx Rate Limiting, Idempotency, Cursor Paging & Outbox Jobs

This document lists **everything implemented** in `backend/` for **Mini Project 3 – System Design (Day 1 & Day 2)**, the exact location of every file, and how to run and verify each requirement. Nothing in `task-tide/` was modified.

---

## 1. Current Live Stack Status

| Service | Address / Port | Purpose |
| --- | --- | --- |
| **MySQL 8.4** (`backend-db-1`) | `localhost:3307` (maps to container `3306`) | Database (`taskdb`, user `taskuser`, password `taskpass`) |
| **Spring Boot API** | `http://localhost:8081` | Application server, JWT validation, outbox worker, mock email provider |
| **nginx** | `http://localhost:8080` | Reverse proxy (`/api/` → `127.0.0.1:8081`) and per-IP rate limiter (`5r/s`, `burst=5`, `429` JSON) |

Seeded demo accounts (automatically created on startup by `DemoUserSeeder` on non-test profiles):

| User | Username (email) | Password | Seeded Task |
| --- | --- | --- | --- |
| **User A** | `alice@example.com` | `password123` | `Alice Starter Task` (Task ID `1`, `HIGH`, `TODO`) |
| **User B** | `bob@example.com` | `password123` | `Bob Starter Task` (Task ID `2`, `MEDIUM`, `TODO`) |

---

## 2. What Is Implemented & Where Every File Lives

### A. Day 1 — nginx Reverse Proxy, Rate Limiting & Stateless RS256 JWT

| Feature | File(s) |
| --- | --- |
| nginx reverse proxy (`8080` → `127.0.0.1:8081`) & rate limiting (`5r/s`, `burst=5 nodelay`, HTTP `429` JSON `{"error":"Too many requests"}`) | `backend/nginx/nginx.conf` |
| RSA 2048-bit keypair (private key signs, public key validates locally) | `backend/src/main/resources/certs/private.pem`, `backend/src/main/resources/certs/public.pem` |
| Key & issuer configuration properties | `backend/src/main/java/com/taskmanager/config/RsaKeyProperties.java`, `backend/src/main/resources/application.properties`, `backend/src/test/resources/application-test.properties` |
| Stateless security filter chain, local `NimbusJwtDecoder` (signature, expiry, issuer), `NimbusJwtEncoder`, custom JSON `401` / `403` handlers | `backend/src/main/java/com/taskmanager/config/SecurityConfig.java` |
| Open endpoints (no token required) | `/api/auth/login`, `/mock/**`, `/actuator/health`, `/actuator/health/**`, `/health`, `/error`, `/`, `/index.html` |
| `POST /api/auth/login` (RS256 JWT, 15-min expiry, user ID in `sub` claim) | `backend/src/main/java/com/taskmanager/controller/AuthController.java`, `backend/src/main/java/com/taskmanager/service/AuthService.java`, `backend/src/main/java/com/taskmanager/dto/request/LoginRequest.java`, `backend/src/main/java/com/taskmanager/dto/response/LoginResponse.java` |
| Ownership check (`403` if another user tries to `PUT`/`PATCH`/`DELETE` a task) | `backend/src/main/java/com/taskmanager/service/CurrentUserProvider.java`, `backend/src/main/java/com/taskmanager/service/TaskService.java`, `backend/src/main/java/com/taskmanager/exception/unchecked/ForbiddenException.java`, `backend/src/main/java/com/taskmanager/exception/unchecked/UnauthorizedException.java` |
| Demo user & task seeder (User A & User B, each with at least one task) | `backend/src/main/java/com/taskmanager/config/DemoUserSeeder.java` |
| Security & Actuator dependencies | `backend/pom.xml` (`spring-boot-starter-oauth2-resource-server`, `spring-boot-starter-actuator`, `spring-security-test`) |

### B. Day 2 — Mock Email Provider, Idempotency, Cursor Paging & Outbox Jobs

| Feature | File(s) |
| --- | --- |
| Fake flaky email provider (`POST /mock/email`, open without token, `mock.failure-rate`, `mock.delay-ms`, deduplicates by `Idempotency-Key`) | `backend/src/main/java/com/taskmanager/controller/MockEmailController.java`, `backend/src/main/java/com/taskmanager/dto/request/MockEmailRequest.java` |
| Idempotent `POST /api/tasks` (`Idempotency-Key` header, SHA-256 request hash, `201` replay, `422` on body mismatch, unique constraint + `DataIntegrityViolationException` concurrency safety, 24h TTL) | `backend/src/main/java/com/taskmanager/model/IdempotencyKeyEntity.java`, `backend/src/main/java/com/taskmanager/repository/IdempotencyKeyRepository.java`, `backend/src/main/java/com/taskmanager/service/IdempotencyService.java`, `backend/src/main/java/com/taskmanager/exception/unchecked/UnprocessableEntityException.java`, `backend/src/main/java/com/taskmanager/controller/TaskController.java` |
| Cursor pagination (`GET /api/tasks?limit=20&after=<cursor>`, newest first, default `20`, cap `100`, `{"items":[...],"nextCursor":"..."}`, `status` filter support, composite index `(status, id)`) | `backend/src/main/java/com/taskmanager/model/Task.java`, `backend/src/main/java/com/taskmanager/repository/TaskRepositoryCustom.java`, `backend/src/main/java/com/taskmanager/repository/TaskRepositoryImpl.java`, `backend/src/main/java/com/taskmanager/dto/response/TaskPageResponse.java`, `backend/src/main/java/com/taskmanager/service/TaskService.java` |
| Outbox email jobs (saved in same transaction as task creation), background worker (`@Scheduled` every 1s, batch 10, `job.id` as `Idempotency-Key`, `2^attempts`s backoff, `DEAD` after 5 failures) | `backend/src/main/java/com/taskmanager/model/EmailJob.java`, `backend/src/main/java/com/taskmanager/model/JobStatus.java`, `backend/src/main/java/com/taskmanager/repository/EmailJobRepository.java`, `backend/src/main/java/com/taskmanager/service/EmailJobWorker.java`, `backend/src/main/java/com/taskmanager/TaskManagerApplication.java` |
| Admin DLQ endpoints (`GET /api/admin/jobs?status=DEAD`, `POST /api/admin/jobs/{id}/retry`) | `backend/src/main/java/com/taskmanager/controller/AdminJobController.java`, `backend/src/main/java/com/taskmanager/dto/response/EmailJobResponse.java` |

### C. Tests, Saved Requests & Rate-Limit Tooling

| Artifact | File |
| --- | --- |
| Integration tests covering JWT login, `401` on **missing / invalid / expired / wrong-issuer** tokens, statelessness (no `HttpSession`), `/actuator/health`, and `403` ownership | `backend/src/test/java/com/taskmanager/integration/TaskManagementIntegrationTest.java` |
| Integration tests covering idempotency (retries, parallel calls, `422`), cursor pagination under concurrent inserts, mock email deduplication, exponential backoff to `DEAD`, and admin retry | `backend/src/test/java/com/taskmanager/integration/Day2SystemDesignIntegrationTest.java` |
| Saved `curl` verification script (paced so it won't trip the `5r/s` limit) | `backend/scripts/test_curls.sh` |
| Concurrent Python rate-limit burst tester (stdlib only, no pip install needed) | `backend/scripts/rate_limit_test.py` |
| Ready-to-import Postman v2.1 collection for all Day 1 & Day 2 requests | `backend/postman/System-Design-JWT-Nginx-Outbox.postman_collection.json` |

---

## 3. How to Start Everything (DB + Spring Boot + nginx)

### Step 1: Start MySQL (Docker)
```bash
cd /Users/mayur/Downloads/task-management-api/backend
docker compose up -d db
docker compose ps
```
Wait until `backend-db-1` shows `(healthy)`. It listens on `localhost:3307` (`taskdb`, `taskuser`, `taskpass`).

### Step 2: Start Spring Boot on port `8081`
```bash
cd /Users/mayur/Downloads/task-management-api/backend
PORT=8081 SERVER_PORT=8081 \
  DB_URL='jdbc:mysql://localhost:3307/taskdb?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC' \
  DB_USERNAME=taskuser \
  DB_PASSWORD=taskpass \
  MOCK_FAILURE_RATE=0.0 \
  MOCK_DELAY_MS=0 \
  ./mvnw spring-boot:run
```
On startup, `DemoUserSeeder` creates User A (`alice@example.com`), User B (`bob@example.com`), and one starter task for each if they don't already exist.

### Step 3: Start nginx on port `8080`
```bash
/opt/homebrew/opt/nginx/bin/nginx -t -c /Users/mayur/Downloads/task-management-api/backend/nginx/nginx.conf
/opt/homebrew/opt/nginx/bin/nginx -c /Users/mayur/Downloads/task-management-api/backend/nginx/nginx.conf
```
Useful nginx commands:
- Reload after editing `nginx.conf`: `/opt/homebrew/opt/nginx/bin/nginx -c /Users/mayur/Downloads/task-management-api/backend/nginx/nginx.conf -s reload`
- Stop nginx: `/opt/homebrew/opt/nginx/bin/nginx -c /Users/mayur/Downloads/task-management-api/backend/nginx/nginx.conf -s stop`

---

## 4. How to Run Every Check & See Expected Output

### A. Run All Saved `curl` Checks
```bash
bash /Users/mayur/Downloads/task-management-api/backend/scripts/test_curls.sh
```
Observed output highlights:
- `GET http://localhost:8081/actuator/health` → `HTTP 200` `{"groups":["liveness","readiness"],"status":"UP"}`
- `GET http://localhost:8080/api/tasks` (missing token) → `HTTP 401` `{"message":"Unauthorized: missing, invalid, or expired token","status":401}`
- `GET http://localhost:8080/api/tasks` (invalid token) → `HTTP 401` `{"message":"Unauthorized: missing, invalid, or expired token","status":401}`
- `POST http://localhost:8080/api/auth/login` (Alice & Bob) → returns RS256 `accessToken` (`expiresIn: 900`)
- `GET http://localhost:8080/api/tasks/1` (Alice fresh token) → `HTTP 200` (`"title":"Alice Starter Task"`, `"userId":1`)
- `GET http://localhost:8080/api/tasks?limit=2` → `HTTP 200` with `items` (newest first) and `nextCursor`
- `POST http://localhost:8080/api/tasks` with same `Idempotency-Key` twice → both `HTTP 201` with the **same task `id`**
- `POST http://localhost:8080/api/tasks` with same `Idempotency-Key` + different body → `HTTP 422` `{"message":"Idempotency-Key was already used with a different request body","status":422}`
- `DELETE http://localhost:8080/api/tasks/1` as Bob → `HTTP 403` `{"message":"You do not have permission to modify this task","status":403}`
- `GET http://localhost:8080/api/admin/jobs` → `HTTP 200` showing email jobs marked `DONE`

### B. Run the Concurrent Python Rate-Limit Script
```bash
python3 /Users/mayur/Downloads/task-management-api/backend/scripts/rate_limit_test.py --requests 25 --concurrency 25
```
Verified output:
```text
Summary:
  HTTP 200: 5
  HTTP 429: 20
Sample 429 body: {"error":"Too many requests"}
```
*(Wait ~2 seconds after a burst before running normal requests again so the rate-limit bucket refills.)*

### C. Use Postman
1. Open Postman → **Import** → select `backend/postman/System-Design-JWT-Nginx-Outbox.postman_collection.json`.
2. Run **1. Health & Auth → Login User A — Alice** and **Login User B — Bob** (the test scripts automatically save `aliceToken` and `bobToken`).
3. Run the requests in folders **2. Tasks, Ownership & Cursor Paging**, **3. Idempotent Task Creation**, and **4. Outbox Jobs & Mock Email Provider**.

### D. Verify Expired Token & Wrong-Issuer Token (plus Full Test Suite & JaCoCo)
```bash
cd /Users/mayur/Downloads/task-management-api/backend
./mvnw verify
```
`TaskManagementIntegrationTest.shouldEnforceJwtAuthStatelessnessAndTaskOwnership` explicitly generates and tests:
- Missing token → `401` JSON
- Invalid token → `401` JSON
- **Expired token** (`exp` in the past) → `401` JSON
- **Wrong-issuer token** (`iss = "wrong-issuer"`) → `401` JSON
- Statelessness (`request.getSession(false) == null`)
- `403` when Bob tries `PUT`, `PATCH`, or `DELETE` on Alice's task
