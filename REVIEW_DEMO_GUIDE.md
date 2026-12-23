# TaskTide — Review & Demo Guide (A to Z)

This guide explains **every concept implemented** in this project (JWT, nginx reverse proxy, rate limiting, idempotency, cursor pagination, async outbox jobs / DLQ, TaskTide frontend, Swagger UI, Prisma Studio, and Docker), **where every file lives and what it does**, **how to run everything**, and **how to explain the outputs during a review**.

---

## 1. Review Checklist Status

| Requirement | Status | Proof |
| --- | --- | --- |
| App, nginx, and database running, and `localhost:8080/api/tasks/1` returns `200` with a fresh token | Done | `docker compose ps`, `curl` with `Authorization: Bearer <token>`, or DevTools Network tab on `http://localhost:8080/tasks/1` |
| All requests saved in Postman or as curls | Done | `backend/postman/System-Design-JWT-Nginx-Outbox.postman_collection.json` & `backend/scripts/test_curls.sh` |
| Two users (A and B), each with at least one task | Done | `alice@example.com` (Task `#1` / starter task) & `bob@example.com` (Task `#2` / starter task), password `password123` |
| Expired token and wrong-issuer token tests | Done | `TaskManagementIntegrationTest.shouldEnforceJwtAuthStatelessnessAndTaskOwnership` |
| Terminal tool / Python script to test rate limiting | Done | `backend/scripts/rate_limit_test.py` (`HTTP 200` + `HTTP 429 {"error":"Too many requests"}`) |

---

## 2. Live URLs & Accounts

| Tool | URL | Notes |
| --- | --- | --- |
| **TaskTide Web App** (via nginx) | http://localhost:8080/ | Login, Register, Dashboard, Board, Tasks, People, Email Jobs, Swagger, Prisma |
| **Swagger UI** | http://localhost:8080/swagger-ui/index.html | Also embedded inside sidebar → **Swagger API** |
| **Prisma Studio** | http://localhost:5555/ | Also embedded inside sidebar → **Prisma Studio** |
| **Health Checks** | http://localhost:8080/health & http://localhost:8080/actuator/health | Open without token (`UP`) |
| **MySQL 8.4** | `localhost:3307` (container `3306`) | DB `taskdb`, user `taskuser`, password `taskpass` |

Seeded demo accounts:
- **User A (Alice):** `alice@example.com` / `password123`
- **User B (Bob):** `bob@example.com` / `password123`
- Or click **Register** on `/login` to create a brand-new user (`POST /api/auth/register`).

---

## 3. Concepts Explained Simply + How Each Is Implemented

### A. JWT Authentication (RS256, Stateless)

**What it is:**
A **JWT (JSON Web Token)** is like a signed digital wristband you receive after logging in. It has three Base64 parts (`header.payload.signature`). Instead of storing sessions in server RAM (`HttpSession`), the server signs the token with a **private RSA key** and verifies every request locally using the **public RSA key** — zero extra network call and zero server session state.

**How ours works:**
1. User sends email + password to `POST /api/auth/login` (or registers via `POST /api/auth/register`).
2. Spring Boot checks the BCrypt password hash and signs a JWT with **RS256** (`private.pem`) containing:
   - `iss`: `task-management-api` (issuer)
   - `sub`: user ID (e.g. `"1"`)
   - `iat`: issued time
   - `exp`: expiry time (**15 minutes** after login)
3. On every `/api/**` request, Spring Security (`NimbusJwtDecoder`) checks **locally** with `public.pem`:
   - Signature matches the public key
   - Token is not expired (`exp`)
   - Issuer matches `task-management-api` (`iss`)
4. Results:
   - Missing, invalid, expired, or wrong-issuer token → **`401 Unauthorized`** JSON: `{"status":401,"message":"Unauthorized: missing, invalid, or expired token"}`
   - Valid token, wrong owner on `PUT`/`PATCH`/`DELETE /api/tasks/{id}` → **`403 Forbidden`** JSON: `{"status":403,"message":"You do not have permission to modify this task"}`
5. Frontend stores the token in **`localStorage`** so multiple tabs in the same browser stay logged in for the 15-minute window, checks `exp` client-side, and syncs logout across tabs via the `storage` event.

**Files & what they do:**
- `backend/src/main/resources/certs/private.pem` — RSA 2048-bit private key (signs JWTs on login/register).
- `backend/src/main/resources/certs/public.pem` — RSA 2048-bit public key (verifies JWTs locally on every request).
- `backend/src/main/java/com/taskmanager/config/RsaKeyProperties.java` — binds `app.jwt.public-key`, `app.jwt.private-key`, and `app.jwt.issuer`.
- `backend/src/main/java/com/taskmanager/config/SecurityConfig.java` — configures `SessionCreationPolicy.STATELESS`, open endpoints (`/api/auth/login`, `/api/auth/register`, `/mock/**`, `/health`, `/actuator/health/**`, `/swagger-ui/**`, `/v3/api-docs/**`, frontend assets), `NimbusJwtDecoder` + `JwtValidators.createDefaultWithIssuer(...)`, `NimbusJwtEncoder`, `BCryptPasswordEncoder`, and JSON `401`/`403` error handlers.
- `backend/src/main/java/com/taskmanager/controller/AuthController.java` — `POST /api/auth/login`, `POST /api/auth/register`, `GET /api/auth/me`.
- `backend/src/main/java/com/taskmanager/service/AuthService.java` — verifies password, registers users, builds and signs RS256 JWT (15-min TTL, `sub` = user ID).
- `backend/src/main/java/com/taskmanager/service/CurrentUserProvider.java` — reads the authenticated user ID (`sub` claim) from `SecurityContextHolder`.
- `backend/src/main/java/com/taskmanager/service/TaskService.java` — enforces `requireOwnership()` on `update`, `patch`, and `delete` (`403` if another user owns the task).
- `frontend/task-tide/interns/mayur-k-s/src/store/authStore.ts` — Zustand + `localStorage` auth store with JWT `exp` check and cross-tab sync.
- `frontend/task-tide/interns/mayur-k-s/src/pages/Login/LoginPage.tsx` — Sign in & Register tabs with Alice/Bob quick-fill buttons.

---

### B. nginx Reverse Proxy & Rate Limiting

**What it is:**
**nginx** sits in front of both the React frontend and the Spring Boot API on port **`8080`**. It forwards traffic and protects the backend from being overwhelmed by too many requests per second from one IP.

**How ours works:**
- `location /api/` → proxied to `api:8081` with:
  - `limit_req_zone $binary_remote_addr zone=api_limit:10m rate=5r/s;`
  - `limit_req zone=api_limit burst=5 nodelay;`
  - `limit_req_status 429;` (overrides nginx's default `503`)
  - `error_page 429 = @rate_limited;` returning `{"error":"Too many requests"}`
- `location ~ ^/(mock|health|actuator|swagger-ui|swagger-ui\.html|v3/api-docs)` → proxied to `api:8081` (not rate-limited).
- `location /` → proxied to `frontend:80` (React SPA).

**Files & what they do:**
- `nginx/nginx.docker.conf` — full-stack Docker gateway config used by `docker-compose.yml`.
- `backend/nginx/nginx.conf` — standalone host nginx config (`127.0.0.1:8081`).
- `backend/scripts/rate_limit_test.py` — Python 3 stdlib concurrent burst tester (`ThreadPoolExecutor`, zero pip packages).

---

### C. Two Users (A & B) with Tasks

**What it is:**
Having two separate accounts lets you prove **authorization / ownership** (`403 Forbidden`): Alice can read/edit/delete her own tasks, and Bob gets `403` when trying to edit or delete Alice's tasks.

**Files & what they do:**
- `backend/src/main/java/com/taskmanager/config/DemoUserSeeder.java` — runs on startup (`@Profile("!test")`), ensures `alice@example.com` and `bob@example.com` exist with BCrypt password `password123` and at least one starter task each.
- `backend/src/test/java/com/taskmanager/config/DemoUserSeederTest.java` — unit tests for the seeder.

---

### D. Expired Token & Wrong-Issuer Token Tests

**What it is:**
Proves that our local JWT verification checks **all three** security properties: signature, expiration (`exp`), and issuer (`iss`).

**File & what it tests:**
- `backend/src/test/java/com/taskmanager/integration/TaskManagementIntegrationTest.java` → `shouldEnforceJwtAuthStatelessnessAndTaskOwnership`:
  - `/actuator/health` open without token → `200`
  - Missing token → `401` JSON
  - Invalid token → `401` JSON
  - **Expired token** (`exp` 5 minutes in the past) → `401` JSON
  - **Wrong-issuer token** (`iss = "wrong-issuer"`) → `401` JSON
  - Bad login credentials → `401` JSON
  - Valid login → RS256 token with `sub = userId`, `iss = "task-management-api"`, 900s (15m) TTL, no `HttpSession`
  - Bob `PUT`/`PATCH`/`DELETE` Alice's task → `403` JSON
  - Alice `PATCH`/`DELETE` her own task → `200`/`204`
  - `POST /api/auth/register` → `201` + JWT, duplicate email → `409`, `GET /api/auth/me` → `200`

---

### E. Idempotency (`Idempotency-Key` on `POST /api/tasks`)

**What it is:**
If a client retries the same `POST /api/tasks` (e.g. slow Wi-Fi or double-click) with the same UUID `Idempotency-Key`, the server returns the **exact same `201` response and task ID** without creating a duplicate row. If the same key is reused with a **different body**, it returns **`422`**.

**Files & what they do:**
- `backend/src/main/java/com/taskmanager/model/IdempotencyKeyEntity.java` — table `idempotency_keys` (unique key, SHA-256 request hash, cached JSON response, 24h `expires_at`).
- `backend/src/main/java/com/taskmanager/service/IdempotencyService.java` — hashes request body, replays stored response on match, throws `422` on mismatch, handles concurrent duplicates via unique constraint + `DataIntegrityViolationException`.
- `backend/src/main/java/com/taskmanager/controller/TaskController.java` — reads `Idempotency-Key` header on `POST /api/tasks`.

---

### F. Cursor Pagination (`GET /api/tasks`)

**What it is:**
Returns newest tasks first (`WHERE id < :after ORDER BY id DESC`) in `{ "items": [...], "nextCursor": "..." }` (`limit` default `20`, capped at `100`, `nextCursor: null` on last page). Unlike page numbers, creating new tasks while scrolling never causes duplicate or skipped rows.

**Files & what they do:**
- `backend/src/main/java/com/taskmanager/model/Task.java` — composite index `(status, id)` (`idx_tasks_status_id`).
- `backend/src/main/java/com/taskmanager/repository/TaskRepositoryImpl.java` — keyset query `findPageByFilters`.
- `backend/src/main/java/com/taskmanager/dto/response/TaskPageResponse.java` — `{ items, nextCursor }` envelope.

---

### G. Async Email Outbox Jobs & Dead Letter Queue (DLQ)

**What it is:**
Instead of calling a slow/flaky email server while the user waits to create a task:
1. Saving a task and inserting a `PENDING` row in `email_jobs` happen in the **same DB transaction** (outbox pattern). The API returns **`201`** immediately.
2. A background worker runs every **1 second**, processes up to 10 due `PENDING` jobs, sends `job.id` as `Idempotency-Key` to `/mock/email`, and marks them **`DONE`**.
3. If the email provider fails, the worker retries with **exponential backoff** (`2^attempts` seconds: 2s, 4s, 8s, 16s). After **5 failed attempts**, it marks the job **`DEAD`** (Dead Letter Queue) so an admin can inspect it and click **Retry** once the provider recovers.

**Files & what they do:**
- `backend/src/main/java/com/taskmanager/controller/MockEmailController.java` — fake email provider (`POST /mock/email`), controlled by `MOCK_FAILURE_RATE` & `MOCK_DELAY_MS`, deduplicates by `Idempotency-Key`.
- `backend/src/main/java/com/taskmanager/model/EmailJob.java` & `JobStatus.java` — `email_jobs` entity (`PENDING`, `DONE`, `DEAD`).
- `backend/src/main/java/com/taskmanager/service/EmailJobWorker.java` — `@Scheduled` worker (batch 10, backoff, DLQ).
- `backend/src/main/java/com/taskmanager/controller/AdminJobController.java` — `GET /api/admin/jobs?status=DEAD` and `POST /api/admin/jobs/{id}/retry`.
- `frontend/task-tide/interns/mayur-k-s/src/pages/Jobs/JobsPage.tsx` — UI table with auto-refresh (3s), status tabs, **Retry** button, and **Test `/mock/email`**.

---

## 4. Saved Requests (Postman & `curl`)

- **Postman Collection:** `backend/postman/System-Design-JWT-Nginx-Outbox.postman_collection.json`
  - Import into Postman → run **1. Health & Auth → Login User A — Alice** and **Login User B — Bob** (auto-saves `aliceToken` & `bobToken`) → run any request in folders 2–4.
- **Saved `curl` Script:** `backend/scripts/test_curls.sh`
  - Runs health, `401` missing/invalid token, login Alice & Bob, `GET /api/tasks/1` (`200`), cursor paging, idempotent `POST` (`201` replay & `422` mismatch), `403` ownership check, and `/api/admin/jobs`.

---

## 5. How to Run Everything

### Start the full stack (Docker Compose)
```bash
cd /Users/mayur/Downloads/task-management-api
docker compose up --build -d
docker compose ps
```

### Verify `GET /api/tasks/1` returns `200` with a fresh token
```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice@example.com","password":"password123"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")

curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/tasks/1
```

### Run all saved `curl` checks
```bash
APP_URL=http://localhost:8080 bash backend/scripts/test_curls.sh
```

### Run rate-limiting burst test
```bash
python3 backend/scripts/rate_limit_test.py --requests 20 --concurrency 20
```

### Run backend tests (expired token, wrong issuer, idempotency, cursor paging, outbox)
```bash
cd /Users/mayur/Downloads/task-management-api/backend
./mvnw verify
```

### Demo Email Outbox Failure → `DEAD` (DLQ) → Retry Recovery
```bash
# 1. Break the mock email provider
MOCK_FAILURE_RATE=1.0 docker compose up -d api

# 2. Create a task in TaskTide and watch http://localhost:8080/jobs
#    Attempts climb 1 -> 2 -> 3 -> 4 -> 5 (waiting 2s, 4s, 8s, 16s) -> DEAD (~30s total)

# 3. Restore provider and click "Retry" on the DEAD job
MOCK_FAILURE_RATE=0.0 docker compose up -d api
```

### Watch live logs
```bash
docker compose logs -f api | grep "Mock email\|Email job"
docker compose logs -f nginx
```

---

## 6. How to Explain Common Outputs During a Review

1. **Why does `http://localhost:8080/api/tasks/1` show `401` in the Chrome address bar?**
   Because browsers do not attach an `Authorization: Bearer <token>` header to plain address-bar requests. That proves the endpoint is properly protected! Use `curl` / Postman / or open `http://localhost:8080/tasks/1` inside TaskTide (DevTools → **Network** → Fetch/XHR → row **`1`** shows **`200 OK`** with your `Authorization` header).
2. **Why do the `429` lines print *before* the `200` lines in `rate_limit_test.py`?**
   The script prints responses in the order they **finish** (`as_completed`). The 15 rejected `429` requests are answered immediately by nginx (~1 ms) without touching Spring Boot or MySQL, while the 5 allowed `200` requests go all the way through Spring Boot → JWT check → MySQL (~20–30 ms).
3. **Why does `Email Jobs` show `DONE` with `Attempts: 0` normally?**
   `attempts` counts **failed** tries. With `MOCK_FAILURE_RATE=0.0`, the first try succeeds immediately, so `attempts` stays `0` and status flips straight from `PENDING` to `DONE`.
4. **Why are there sometimes 6 `HTTP 200` responses instead of 5 in a burst test?**
   `rate=5r/s` with `burst=5 nodelay` allows 5 instant burst slots, and 1 extra slot can refill during the few milliseconds the burst runs.
5. **Why does opening another browser tab stay logged in now?**
   The frontend stores the JWT in `localStorage` (shared across tabs in the same browser), checks the token's `exp` claim (15-minute lifetime), and listens to the `storage` event so logging out in one tab logs out every tab.
