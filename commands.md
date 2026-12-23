# Commands Cheat Sheet

Run these from the project root (`/Users/mayur/Downloads/task-management-api`).

## 1. JWT Demo (RS256, `iss`, `sub`, 15-min `exp`, `401`, `403`, Expired & Wrong Issuer)
```bash
bash backend/scripts/jwt_test.sh
```

**How to show JWT output in Postman:**
1. Open **Collections** (cube icon) → **`Task Management API — System Design (...)`** → **`1. Health & Auth`**.
2. Click **`POST Login User A — Alice (saves aliceToken)`** → press **Send**.
   - Shows `200 OK` with `accessToken` (RS256 JWT), `"tokenType": "Bearer"`, `"expiresIn": 900` (15 min), `userId`, `name`, `email`.
   - Automatically saves `aliceToken` in collection variables.
3. Click **`GET Missing Token -> 401 JSON`** and **`GET Invalid Token -> 401 JSON`** → press **Send** (both return `401`).
4. Open **`2. Tasks, Ownership & Cursor Paging`** → **`GET /api/tasks/1`** → press **Send** (`200 OK`, uses `Authorization: Bearer {{aliceToken}}`).
5. Click **`POST Login User B — Bob`**, then **`DEL Bob DELETE Alice's Task -> 403 Forbidden`** → press **Send** (`403 Forbidden`).

**Where JWT is implemented:**
| Layer | File | What it does |
| --- | --- | --- |
| Single-command test script | `backend/scripts/jwt_test.sh` | Runs `401`, invalid `401`, RS256 decode + `TTL=900s`, `200`, `403`, and expired/wrong-issuer tests |
| JWT generation (`issueResponse`) | `backend/src/main/java/com/taskmanager/service/AuthService.java` | Signs RS256 JWT with `iss`, `sub` (user ID), `iat`, `exp` (+15 min) |
| Auth endpoints | `backend/src/main/java/com/taskmanager/controller/AuthController.java` | `POST /api/auth/login`, `POST /api/auth/register`, `GET /api/auth/me` |
| Validation & stateless filter chain | `backend/src/main/java/com/taskmanager/config/SecurityConfig.java` | `SessionCreationPolicy.STATELESS`, `NimbusJwtDecoder` (public key + issuer check), `NimbusJwtEncoder`, JSON `401`/`403` |
| Key & issuer config | `backend/src/main/java/com/taskmanager/config/RsaKeyProperties.java` | Binds `app.jwt.public-key`, `app.jwt.private-key`, `app.jwt.issuer` |
| RSA keypair | `backend/src/main/resources/certs/private.pem`, `backend/src/main/resources/certs/public.pem` | `private.pem` signs tokens; `public.pem` verifies tokens locally |
| Current user extractor | `backend/src/main/java/com/taskmanager/service/CurrentUserProvider.java` | Reads user ID from JWT `sub` claim |
| Frontend token storage | `frontend/task-tide/interns/mayur-k-s/src/store/authStore.ts` | Stores JWT in `localStorage`, checks `exp`, syncs logout across tabs |
| Expired & wrong-issuer tests | `backend/src/test/java/com/taskmanager/integration/TaskManagementIntegrationTest.java` | Asserts `401` on expired & wrong-issuer tokens, statelessness, and `403` ownership |

## 2. nginx & Rate Limiting Burst Test (HTTP 200 + HTTP 429 JSON)
```bash
# Check nginx container & Server header
docker compose ps nginx
curl -s -I http://localhost:8080/api/tasks | grep -iE "^(HTTP|Server:)"

# Rate-limiting burst test
python3 backend/scripts/rate_limit_test.py --requests 20 --concurrency 20
```

**Where nginx & rate limiting are implemented:**
| Layer | File | What it does |
| --- | --- | --- |
| Docker nginx config (active) | `nginx/nginx.docker.conf` | Sets `limit_req_zone` (`rate=5r/s`), `limit_req burst=5 nodelay`, `limit_req_status 429`, and returns JSON `{"error":"Too many requests"}` on `/api/` |
| Standalone host nginx config | `backend/nginx/nginx.conf` | Same `5r/s` + `burst=5` + `429` JSON rules for running nginx directly on the host (`127.0.0.1:8081`) |
| Docker Compose wiring | `docker-compose.yml` | Mounts `nginx/nginx.docker.conf` into the `nginx` container on port `8080` |
| Python burst tester | `backend/scripts/rate_limit_test.py` | Fires concurrent requests using `ThreadPoolExecutor` and prints the `200` vs `429` summary and sample JSON body |

## 3. Reverse Proxy Demo (nginx hides Spring Boot `8081` behind `8080`)
```bash
# 1. Prove Spring Boot (8081) is NOT directly accessible (expect Connection refused)
curl -i http://localhost:8081/health

# 2. Prove nginx (8080) forwards to Spring Boot (expect HTTP 200, Server: nginx, status UP)
curl -i http://localhost:8080/health

# 3. Prove nginx forwards frontend (/) and backend (/api/tasks)
curl -s -I http://localhost:8080/ | grep -iE "^(HTTP|Server:)"
curl -s -I http://localhost:8080/api/tasks | grep -iE "^(HTTP|Server:)"

# 4. Watch live proxied requests
docker compose logs -f nginx
```

**Routing rules (in `nginx/nginx.docker.conf`):**
- `/api/` → `http://api:8081` (rate-limited `5r/s`, `burst=5 nodelay`, `429` JSON)
- `/mock`, `/health`, `/actuator`, `/swagger-ui`, `/v3/api-docs` → `http://api:8081`
- `/` → `http://frontend:80` (React SPA)

## 4. Idempotency Test (201, replay 201 same ID, 422 mismatch, 409 duplicate active title)
```bash
bash backend/scripts/idempotency_test.sh
```

**Where idempotency is implemented:**
| Layer | File | What it does |
| --- | --- | --- |
| Core service | `backend/src/main/java/com/taskmanager/service/IdempotencyService.java` | SHA-256 request hashing, 24h cache replay (`201`), mismatch check (`422`), concurrency safety via `DataIntegrityViolationException` |
| Entity (`idempotency_keys`) | `backend/src/main/java/com/taskmanager/model/IdempotencyKeyEntity.java` | Stores unique `idempotency_key`, `request_hash`, `response_json`, and `expires_at` (+24h) |
| Repository | `backend/src/main/java/com/taskmanager/repository/IdempotencyKeyRepository.java` | Looks up stored keys via `findByIdempotencyKey` |
| Controller | `backend/src/main/java/com/taskmanager/controller/TaskController.java` | Reads the `Idempotency-Key` header on `POST /api/tasks` |
| 422 exception | `backend/src/main/java/com/taskmanager/exception/unchecked/UnprocessableEntityException.java` | Returns `422` when a key is reused with a different request body |
| Duplicate active task (409) | `backend/src/main/java/com/taskmanager/service/TaskService.java`, `backend/src/main/java/com/taskmanager/repository/TaskRepository.java`, `backend/src/main/java/com/taskmanager/exception/unchecked/DuplicateTaskException.java` | Blocks creating the same title (case-insensitive) for the same user while active (`status != DONE`); allows recreating once `DONE` |
| Email delivery idempotency | `backend/src/main/java/com/taskmanager/service/EmailJobWorker.java`, `backend/src/main/java/com/taskmanager/controller/MockEmailController.java` | Worker sends `job.id` as `Idempotency-Key`; mock provider ignores duplicate keys |
| Frontend header | `frontend/task-tide/interns/mayur-k-s/src/api/tasks.ts`, `frontend/task-tide/interns/mayur-k-s/src/pages/TaskForm/TaskFormPage.tsx` | Generates and sends a UUID `Idempotency-Key` when creating a task |
| Automated tests | `backend/src/test/java/com/taskmanager/integration/Day2SystemDesignIntegrationTest.java` | Tests retries, parallel duplicates, `422` mismatch, `409` active duplicate, and `201` after `DONE` |
| Live test script | `backend/scripts/idempotency_test.sh` | Runs the live `curl` verification (`201`, `201`, `422`, `409`) |

## 5. Cursor Pagination Demo (`limit`, `after`, `nextCursor`, Status Filter)
**UI Demo:** Open **http://localhost:8080/tasks** → scroll to bottom → click **`Load more`** (loads 10 newest tasks first, then older tasks with `after=<nextCursor>`).

**Postman Demo:** Open **`System-Design-JWT-Nginx-Outbox`** → **`2. Tasks, Ownership & Cursor Paging`**:
1. Run **`GET List Tasks — Page 1 (limit=2, saves nextCursor)`** (newest 2 tasks + `nextCursor`).
2. Run **`GET List Tasks — Page 2 (with after cursor)`** (next 2 older tasks, `id < nextCursor`).
3. Run **`GET List Tasks — Status Filter + Cursor`** (`status=TODO&limit=2`).

**Automated Test (creates 25 tasks, inserts mid-paging, checks 0 duplicates):**
```bash
cd backend && ./mvnw test -Dtest=Day2SystemDesignIntegrationTest#shouldPageNewestFirstWithCursorWithoutDuplicatesWhenNewTasksCreated
```

**Where cursor pagination is implemented:**
| Layer | File | What it does |
| --- | --- | --- |
| Composite index `(status, id)` | `backend/src/main/java/com/taskmanager/model/Task.java` | Speeds up filtered keyset pagination queries |
| Keyset query | `backend/src/main/java/com/taskmanager/repository/TaskRepositoryImpl.java` | Runs `WHERE id < :afterId ORDER BY id DESC` with `setMaxResults(limit + 1)` |
| Service logic | `backend/src/main/java/com/taskmanager/service/TaskService.java` | `searchPage()` defaults `limit=20`, caps at `100`, computes `nextCursor` (`null` on last page) |
| Response envelope | `backend/src/main/java/com/taskmanager/dto/response/TaskPageResponse.java` | Returns `{"items": [...], "nextCursor": "..."}` |
| Frontend `Load more` | `frontend/task-tide/interns/mayur-k-s/src/pages/Tasks/TasksPage.tsx`, `frontend/task-tide/interns/mayur-k-s/src/api/useTasksQuery.ts` | Uses `useInfiniteQuery` with `nextCursor` as `pageParam` |

## 6. All Saved `curl` Checks (401, login A & B, 200, cursor paging, idempotency, 403, jobs)
```bash
APP_URL=http://localhost:8080 bash backend/scripts/test_curls.sh
```

**Where saved requests & core endpoints are implemented:**
| Layer | File | What it does |
| --- | --- | --- |
| Saved `curl` script | `backend/scripts/test_curls.sh` | Runs health, `401`, login A & B, `GET /api/tasks/1`, cursor paging, idempotency (`201`/`422`), `403`, and `/api/admin/jobs` |
| Postman collection (Day 1 & 2) | `backend/postman/System-Design-JWT-Nginx-Outbox.postman_collection.json` | All requests with `pm.test(...)` assertions (run with `Delay: 300ms`) |
| Legacy CRUD Postman collection | `backend/postman/Task-Management-API.postman_collection.json` | Earlier full CRUD & edge-case collection |
| Ownership check (`403`) | `backend/src/main/java/com/taskmanager/service/CurrentUserProvider.java`, `backend/src/main/java/com/taskmanager/service/TaskService.java`, `backend/src/main/java/com/taskmanager/exception/unchecked/ForbiddenException.java` | Restricts `PUT`/`PATCH`/`DELETE` on tasks to the owner |
| Cursor pagination | `backend/src/main/java/com/taskmanager/model/Task.java`, `backend/src/main/java/com/taskmanager/repository/TaskRepositoryImpl.java`, `backend/src/main/java/com/taskmanager/dto/response/TaskPageResponse.java` | Keyset pagination (`WHERE id < :after ORDER BY id DESC`), composite index `(status, id)` |
| Demo Users A & B seeder | `backend/src/main/java/com/taskmanager/config/DemoUserSeeder.java` | Seeds `alice@example.com` and `bob@example.com` (`password123`) with starter tasks |

## 7. Email Outbox Failure (DLQ / `DEAD`), Fake Email Provider & Retry Demo
```bash
# Option A: Turn on 30% random failures (run Mock-Email-Provider.postman_collection.json to see some 200 + some 500)
MOCK_FAILURE_RATE=0.3 docker compose up -d api

# Option B: Break the mock email provider completely (create a task and watch http://localhost:8080/jobs go DEAD)
MOCK_FAILURE_RATE=1.0 docker compose up -d api

# Restore the mock email provider (then click Retry on the DEAD job)
MOCK_FAILURE_RATE=0.0 docker compose up -d api

# Watch fake email provider log lines
docker compose logs -f api | grep "Mock email"
```

**Where email outbox, fake email provider & DLQ are implemented:**
| Layer | File | What it does |
| --- | --- | --- |
| Fake email Postman collection | `backend/postman/Mock-Email-Provider.postman_collection.json` | Tests fresh send (`200 sent`), duplicate key (`200 duplicate_ignored`), and 8 flaky calls (mix of `200` and `500` when `MOCK_FAILURE_RATE=0.3`) |
| Job entity & status enum | `backend/src/main/java/com/taskmanager/model/EmailJob.java`, `backend/src/main/java/com/taskmanager/model/JobStatus.java` | `email_jobs` table (`PENDING`, `DONE`, `DEAD`), exponential backoff (`2^attempts`s), `DEAD` after 5 failures |
| Job repository | `backend/src/main/java/com/taskmanager/repository/EmailJobRepository.java` | Queries due `PENDING` jobs and filters jobs by status |
| Transactional outbox write | `backend/src/main/java/com/taskmanager/service/TaskService.java` | Saves `Task` + `PENDING` `EmailJob` in the same transaction on create |
| Background worker | `backend/src/main/java/com/taskmanager/service/EmailJobWorker.java`, `backend/src/main/java/com/taskmanager/TaskManagerApplication.java` | `@EnableScheduling` + `@Scheduled` (every 1s, batch 10), sends `job.id` as `Idempotency-Key` |
| Fake flaky email provider | `backend/src/main/java/com/taskmanager/controller/MockEmailController.java`, `backend/src/main/java/com/taskmanager/dto/request/MockEmailRequest.java` | `POST /mock/email` (open), reads `MOCK_FAILURE_RATE` & `MOCK_DELAY_MS`, deduplicates by `Idempotency-Key` |
| Admin DLQ endpoints | `backend/src/main/java/com/taskmanager/controller/AdminJobController.java`, `backend/src/main/java/com/taskmanager/dto/response/EmailJobResponse.java` | `GET /api/admin/jobs?status=DEAD` and `POST /api/admin/jobs/{id}/retry` |
| Frontend Email Jobs UI | `frontend/task-tide/interns/mayur-k-s/src/pages/Jobs/JobsPage.tsx`, `frontend/task-tide/interns/mayur-k-s/src/api/jobs.ts` | Auto-refreshing table (3s), status tabs, **Retry** button, **Test `/mock/email`** |

## 8. Docker Stack Commands
```bash
# Start / rebuild all 5 services (db, api, frontend, nginx, prisma-studio)
docker compose up --build -d

# Check container status
docker compose ps

# Watch nginx logs
docker compose logs -f nginx

# Watch email outbox worker + mock provider logs
docker compose logs -f api | grep "Mock email\|Email job"
```

**Where Docker & gateway config are implemented:**
| Layer | File | What it does |
| --- | --- | --- |
| Full-stack Compose | `docker-compose.yml` | Runs `db` (MySQL 8.4), `api`, `prisma-studio`, `frontend`, and `nginx` |
| nginx gateway config | `nginx/nginx.docker.conf` | Routes `/api/` (rate-limited), `/mock`, `/health`, `/actuator`, `/swagger-ui`, `/v3/api-docs` → `api:8081`, and `/` → `frontend:80` |
| Backend Dockerfile | `backend/Dockerfile` | Multi-stage Maven build (runs `./mvnw -B clean verify`) + Java 21 JRE runtime |
| Prisma Studio Dockerfile & schema | `backend/Dockerfile.studio`, `backend/prisma/schema.prisma` | Runs Prisma Studio on port `5555` for `users`, `tasks`, `email_jobs`, `idempotency_keys` |
| Frontend Dockerfile & SPA nginx | `frontend/task-tide/interns/mayur-k-s/Dockerfile`, `frontend/task-tide/interns/mayur-k-s/nginx.conf` | Builds Vite React app and serves it with SPA fallback (`try_files`) |

## 9. Automated Tests (Expired Token, Wrong Issuer, Idempotency, Cursor Paging, Outbox)
```bash
cd backend && ./mvnw verify
```

**Where automated tests are implemented:**
| Layer | File | What it tests |
| --- | --- | --- |
| JWT, Expired, Wrong Issuer, `403`, Register, `/me` | `backend/src/test/java/com/taskmanager/integration/TaskManagementIntegrationTest.java` | Missing/invalid/**expired**/**wrong-issuer** token → `401`, statelessness, `403` ownership, `/actuator/health`, `/api/auth/register`, `/api/auth/me` |
| Idempotency, Cursor Paging, Outbox, DLQ | `backend/src/test/java/com/taskmanager/integration/Day2SystemDesignIntegrationTest.java` | Retries, parallel duplicates, `422` mismatch, `409` active duplicate, `201` after `DONE`, cursor paging under inserts, mock email dedup, backoff to `DEAD`, admin retry |
| Demo user seeder unit tests | `backend/src/test/java/com/taskmanager/config/DemoUserSeederTest.java` | Verifies seeding Alice/Bob and starter tasks |
| CORS config unit tests | `backend/src/test/java/com/taskmanager/config/WebCorsConfigTest.java` | Verifies allowed origins, methods, and `Idempotency-Key` header |
| Maven & JaCoCo config | `backend/pom.xml` | Enforces 80% line & branch coverage on `./mvnw verify` |

## 10. Quick URLs
- **TaskTide App:** http://localhost:8080/
- **Swagger UI:** http://localhost:8080/swagger-ui/index.html
- **Prisma Studio:** http://localhost:5555/
- **Health:** http://localhost:8080/health & http://localhost:8080/actuator/health
