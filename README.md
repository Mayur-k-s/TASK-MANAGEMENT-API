# Task Management API

A production-ready Spring Boot REST API for managing users and the tasks assigned to them, persisted in **MySQL** using **Spring Data JPA** and **Hibernate**, packaged with multi-stage **Docker**, tested with **100% JaCoCo line & branch coverage**, and deployed continuously to **Render** with **Aiven Cloud MySQL**.

- **Live API:** https://task-management-api-bza7.onrender.com (`/health`, `/api/users`, `/api/tasks`, plus built-in Web UI at `/` on the latest Compose/local build)
- **Documentation:** [Architecture & Design Patterns](docs/design-patterns.md) · [SOLID Audit](docs/solid-audit.md) · [Concept Reference Guide](MASTER_GUIDE.md)

## Features

- User CRUD and partial update operations (`POST`, `GET`, `PUT`, `PATCH`, `DELETE`)
- Task CRUD and partial update operations (`POST`, `GET`, `PUT`, `PATCH`, `DELETE`)
- Many-to-one lazy relationship between tasks and users (`user_id` foreign key to `users.id`)
- Task due dates (`yyyy-MM-dd`) with computed `overdue` status via an injectable `Clock`
- Task priorities (`LOW`, `MEDIUM`, `HIGH`) stored as strings with sensible defaults (`MEDIUM`)
- Database-side filtering (`status`, `userId`, `priority`, `overdue`) and sorting (`priority`, `dueDate`) with N+1 prevention via `JOIN FETCH` and `@EntityGraph`
- Request validation with field-level error messages (`@Valid`)
- Service-level case-insensitive duplicate-email protection, user-task delete conflict protection, and database unique/foreign-key constraint handling (`409 Conflict`)
- Automatic whitespace trimming on user names
- MySQL persistence via Spring Data JPA + HikariCP connection pooling
- Centralized JSON error responses (`400`, `404`, `405`, `409`, `415`, `500`, `503`)
- Database-backed readiness endpoint (`GET /health`) and externalized CORS (`CORS_ALLOWED_ORIGINS`)
- Built-in lightweight **Web Frontend** (`src/main/resources/static/index.html` at `/`) to manage users and tasks, test `PUT`/`PATCH` (including empty `{}` error handling), toggle priorities/due dates, filter & sort tasks, monitor `/health`, and inspect live JSON responses
- Multi-stage Java 21 Docker build ([Dockerfile](Dockerfile)) + single-command **Docker Compose** stack ([docker-compose.yml](docker-compose.yml): MySQL 8.4 + Spring Boot API + Prisma Studio) + Render Blueprint ([render.yaml](render.yaml))
- Interactive **Swagger UI** and OpenAPI 3.1 docs (`springdoc-openapi-starter-webmvc-ui`, enabled locally and in Docker Compose)
- **Automated test suite** (`148` JUnit test executions across `121` test methods: `98` unit, `40` slice, `10` integration) enforced at **100% line & branch coverage** via JaCoCo `0.8.16`
- Comprehensive **Postman collection** (`140` requests covering main flows, edge cases, `PATCH`, `dueDate`, `priority`, errors, and cleanup)

## Technology

| Component | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 4.1.2 |
| Web / API | Spring MVC + Embedded Tomcat |
| Persistence | Spring Data JPA + Hibernate + HikariCP |
| Database | MySQL 8.x+ (`mysql-connector-j`) |
| Validation | Jakarta Bean Validation (Hibernate Validator) |
| JSON | Jackson 3 (`tools.jackson`) |
| API Docs | SpringDoc OpenAPI / Swagger UI (`3.2.1`) |
| Build | Maven / Maven Wrapper (`mvnw`) |
| Containers | Docker multi-stage build ([Dockerfile](Dockerfile)), [Dockerfile.studio](Dockerfile.studio), and [docker-compose.yml](docker-compose.yml) (MySQL 8.4 + API + Prisma Studio) |
| Cloud Hosting | Render Web Service (`render.yaml`) + Aiven Cloud MySQL 8.4 (TLS `sslMode=REQUIRED`) |
| CI / CD | GitHub Actions ([commit-check.yml](.github/workflows/commit-check.yml), [pr-title-check.yml](.github/workflows/pr-title-check.yml), [version-check.yml](.github/workflows/version-check.yml), [coverage.yml](.github/workflows/coverage.yml) `100%`, [sonarqube.yml](.github/workflows/sonarqube.yml)) + Render Auto-Deploy |
| Test Tooling | JUnit 5, Mockito, MockMvc, H2, JaCoCo `0.8.16` (`148` test executions / `121` test methods), Postman Collection (`140` requests) |

## Architecture & Data Flow

### 1. System & Continuous Deployment Architecture

```mermaid
flowchart LR
    DEV["Developer Push / PR"] -->|"PR Checks: Commit, Title, Version, Coverage, Sonar"| GH["GitHub Actions (main)"]
    GH -->|"Auto-Deploy on main"| RND["Render Web Service (Docker / port 10000)"]
    CLIENTS["Clients: Postman / Newman / curl / Web Apps"] -->|"HTTPS JSON (/api/**, /health)"| RND
    RND -->|"JDBC + TLS (sslMode=REQUIRED)"| CLOUDDB["Aiven Cloud MySQL 8.4 (defaultdb)"]
    LOCAL["Local Dev / Docker (port 8080)"] -->|"JDBC (.env)"| LOCALDB["Local MySQL 8/9 (taskdb)"]
    TESTS["./mvnw clean verify"] -->|"Spring Test Profile (test)"| H2["In-Memory H2 (MySQL Mode)"]
```

### 2. End-to-End Request & Data Flow Across All Layers

```mermaid
flowchart TD
    REQ["HTTP Request (JSON / Query / Path Params / Origin)"] --> WEB

    subgraph WEB["Web & Validation Layer"]
        FILTER["Embedded Tomcat (0.0.0.0:PORT) -> WebCorsConfig -> Jackson 3 & @Valid"]
    end

    subgraph CTRL["Controller Layer (DTOs & HTTP Only)"]
        HC["HealthController (/health)"]
        UC["UserController (/api/users)"]
        TC["TaskController (/api/tasks)"]
    end

    subgraph SVC["Service Layer (@Transactional & Domain Rules)"]
        DHS["DatabaseHealthService (isValid probe)"]
        US["UserService"]
        TS["TaskService (injectable Clock)"]
        UL["UserLookup (404 check)"]
        DDV["TaskDueDateValidator"]
        PR["PatchRequest.requireChangedFields"]
    end

    subgraph MAP["Mapper Layer (DTO <-> Entity)"]
        UM["UserMapper (trim name, User <-> UserResponse)"]
        TM["TaskMapper (TODO/MEDIUM defaults, Task.isOverdue -> TaskResponse)"]
    end

    subgraph REPO["Repository & Criteria Layer"]
        UR["UserRepository (findByEmailIgnoreCase)"]
        TOQ["TaskOwnershipQuery (existsByUserId)"]
        TR["TaskRepository (JpaRepository + Custom)"]
        TRI["TaskRepositoryImpl (JOIN FETCH User + Strategy Registry)"]
        SPEC["TaskSpecifications (withFilters non-null predicates)"]
        STRAT["TaskSortStrategy (PrioritySort / DueDateSort)"]
    end

    subgraph DB["Persistence Layer"]
        HIKARI["Hibernate ORM 7 + HikariCP Pool"]
        MYSQL["MySQL 8/9 (users & tasks tables, FK user_id)"]
    end

    subgraph ERRH["Cross-Cutting Error Handling"]
        ERR["GlobalExceptionHandler (@RestControllerAdvice)"]
        ERES["JSON Error Response (400 / 404 / 405 / 409 / 415 / 503 / 500)"]
    end

    RES["HTTP JSON Response (200 / 201 / 204 / 503)"]

    FILTER -->|"Valid Request DTO / Query Args"| CTRL
    FILTER -.->|"Validation / Malformed JSON / Bad Param / CORS"| ERR

    HC --> DHS
    UC --> US
    TC --> TS

    US --> UL
    US --> TOQ
    US --> PR
    TS --> UL
    TS --> DDV
    TS --> PR

    US <-->|"Entity <-> DTO"| UM
    TS <-->|"Entity <-> DTO"| TM

    UL --> UR
    US --> UR
    TOQ --> TR
    TS --> TR
    TR --> TRI
    TRI --> SPEC
    TRI --> STRAT

    UR --> HIKARI
    TRI --> HIKARI
    DHS --> HIKARI
    HIKARI <-->|"JDBC / SQL"| MYSQL

    UM -->|"UserResponse"| RES
    TM -->|"TaskResponse (priority, dueDate, overdue)"| RES
    DHS -->|"200 UP / 503 DOWN"| RES

    SVC -.->|"BadRequest / NotFound / Conflict"| ERR
    HIKARI -.->|"DataIntegrity (409) / Connection Failure (503)"| ERR
    ERR --> ERES
```

### 3. Design & Layer Decisions

- **JPA `@Entity` classes (`User`, `Task`):** Replaced Java records because JPA requires non-final entities with a `protected` no-argument constructor and managed identity (`@GeneratedValue(strategy = GenerationType.IDENTITY)`). Enums (`TaskStatus`, `TaskPriority`) are stored with `@Enumerated(EnumType.STRING)` rather than ordinals so adding/reordering values cannot corrupt rows.
- **`LAZY` `@ManyToOne` relationship:** `Task.user` uses `@ManyToOne(fetch = FetchType.LAZY, optional = false)` joined via `user_id` (`nullable = false`), with no `@OneToMany` collection on `User`. This avoids unintended eager graph loading while still enforcing foreign-key integrity at the database level.
- **Spring Data JPA repositories & DB-side search:** `UserRepository` (`findByEmailIgnoreCase`) and `TaskRepository` (`TaskRepositoryCustom` / `TaskRepositoryImpl`, `TaskOwnershipQuery`) push filtering (`TaskSpecifications`) and sorting (`TaskSortStrategy` `CASE` expressions for `priority` ranking `HIGH -> MEDIUM -> LOW` and null-last `dueDate` ordering) into MySQL SQL queries, with `JOIN FETCH` on `Task.user` in `findByFilters` and `@EntityGraph(attributePaths = "user")` on `findById` to prevent N+1 SQL statements.
- **Transactions & `open-in-view=false`:** Write service methods use `@Transactional` and read methods use `@Transactional(readOnly = true)`, completing entity-to-DTO mapping inside the transaction boundary so DB connections are released before JSON serialization.
- **Database failure & constraint mapping:** `GlobalExceptionHandler` translates database constraint violations (`DataIntegrityViolationException`) into `409 Conflict` and runtime connection/transaction failures (`DataAccessResourceFailureException`, `CannotCreateTransactionException`) into `503 Service Unavailable` without exposing SQL or connection strings.
- **Avoiding circular dependencies:** `TaskService` depends on `TaskRepository` and `UserLookup` (`UserRepository`), while `UserService` depends on `UserRepository`, `UserLookup`, and the narrow `TaskOwnershipQuery` slice rather than services injecting each other. See [docs/design-patterns.md](docs/design-patterns.md) for all six documented patterns.

## Getting Started

### Prerequisites

- JDK 21 (or newer, compiled with `--release 21`)
- MySQL 8.x (or newer, e.g. MySQL 9.x)

### 1. Install and start MySQL (macOS)

Install and start MySQL using Homebrew:

```bash
brew install mysql
brew services start mysql
```

Verify MySQL is running:

```bash
mysql --version
```

### 2. Create the database and dedicated user

Connect to MySQL as an admin user (for example `mysql -u root -p` or `mysql -u root` on a fresh local Homebrew install) and create a dedicated database and non-root user for the application:

```sql
CREATE DATABASE IF NOT EXISTS taskdb
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'taskuser'@'localhost' IDENTIFIED BY 'your_strong_password';
GRANT ALL PRIVILEGES ON taskdb.* TO 'taskuser'@'localhost';
FLUSH PRIVILEGES;
```

Always use a dedicated application user like `taskuser` rather than `root`.

> Note: Existing `data/*.json` files from earlier versions are not imported; the MySQL database starts empty (`data/` remains ignored in `.gitignore`).

### 3. Configure environment variables

Copy `.env.example` to `.env` (`.env` is git-ignored and must never be committed) and set your actual password:

```bash
cp .env.example .env
```

`.env.example`:

```dotenv
# Copy to .env for local development (.env is git-ignored; never commit real secrets)
# Local MySQL (leave DB_URL unset to default to jdbc:mysql://localhost:3306/${DB_NAME})
# Cloud MySQL example: DB_URL=jdbc:mysql://your-host:3306/taskdb?sslMode=REQUIRED&serverTimezone=UTC
DB_NAME=taskdb
DB_USERNAME=taskuser
DB_PASSWORD=change_me
# Prisma Studio (optional; points to either local MySQL or Aiven cloud MySQL):
# PRISMA_DATABASE_URL="mysql://taskuser:change_me@localhost:3306/taskdb"
# Cloud Aiven example:
# PRISMA_DATABASE_URL="mysql://avnadmin:change_me@your-host:18820/defaultdb?sslaccept=accept_invalid_certs"
# PORT=8080
# CORS_ALLOWED_ORIGINS=http://localhost:3000,http://localhost:8080
```

Load the environment variables into your shell before starting the app:

```bash
set -a
source .env
set +a
```

`DB_PASSWORD` intentionally has no default in `application.properties`, so the application fails loudly if it is omitted. Never hard-code database passwords in `application.properties` or Java source files.

### 4. Run the application

macOS/Linux:

```bash
./mvnw spring-boot:run
```

Windows:

```bat
mvnw.cmd spring-boot:run
```

Without the Maven Wrapper:

```bash
mvn spring-boot:run
```

The API starts at `http://localhost:8080` (`0.0.0.0`). The application name and port can be configured via environment variables (`SPRING_APPLICATION_NAME`, `PORT` or `SERVER_PORT`):

```bash
PORT=9090 ./mvnw spring-boot:run
```

### Build & Compile Check

```bash
./mvnw clean package
java -jar target/task-management-api-0.1.4-SNAPSHOT.jar
```

Compile check:

```bash
./mvnw -q compile
```

Run tests and full coverage check (`./mvnw clean verify` uses H2 in-memory with no MySQL or `.env` needed; see [Testing](#testing) below):

```bash
./mvnw clean verify
```

## Docker & Cloud Deployment (Render + Cloud MySQL)

### Run Everything with Docker Compose (Single Command)

Run the full local stack (MySQL 8.4 `db` + Spring Boot `api` with Web UI & Swagger UI + `prisma-studio`) in one command without touching local Homebrew MySQL or Cloud credentials in `.env`:

```bash
docker compose up --build
```

Once healthy, open:
- **Web Frontend UI:** http://localhost:8080/
- **API Health Check:** http://localhost:8080/health (`{"status":"UP","database":"UP"}`)
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **Prisma Studio (DB UI):** http://localhost:5555

Optional port overrides (if `8080`, `5555`, or `3307` are already busy locally):

```bash
PORT=18080 PRISMA_STUDIO_PORT=15555 DB_HOST_PORT=13307 docker compose up --build
```

Stop containers (keep persistent MySQL volume `mysql_data`), or reset data cleanly (`-v`):

```bash
docker compose down
docker compose down -v
```

### Run Standalone API Container with Docker

Build the multi-stage Java 21 image (this runs `./mvnw -B clean verify` inside the builder stage):

```bash
docker build -t task-management-api:local .
```

Run the container against a MySQL database (`SPRING_PROFILES_ACTIVE=prod` is enabled by default in `Dockerfile`, binding to `0.0.0.0:${PORT:-8080}`):

```bash
docker run --rm -p 10000:10000 \
  -e PORT=10000 \
  -e DB_URL="jdbc:mysql://host.docker.internal:3306/taskdb?allowPublicKeyRetrieval=true&useSSL=false" \
  -e DB_NAME=taskdb \
  -e DB_USERNAME=taskuser \
  -e DB_PASSWORD="your_password" \
  -e CORS_ALLOWED_ORIGINS="http://localhost:3000,http://localhost:8080" \
  task-management-api:local
```

### Environment Variables

| Variable | Required | Default (Local / Prod) | Purpose |
|---|---|---|---|
| `DB_URL` | Cloud MySQL | `jdbc:mysql://localhost:3306/${DB_NAME:taskdb}` | Full JDBC URL (set with `?sslMode=REQUIRED&serverTimezone=UTC` for cloud MySQL) |
| `DB_NAME` | Local | `taskdb` | Schema name used when `DB_URL` is omitted |
| `DB_USERNAME` | Yes (or default) | `taskuser` | Database user |
| `DB_PASSWORD` | **Yes** (no default) | *(fails startup if missing)* | Database password |
| `PORT` | Injected by Render | `8080` | HTTP server port (`server.address=0.0.0.0`) |
| `SPRING_PROFILES_ACTIVE` | Prod / Docker | `default` locally / `prod` in Docker | Activates `application-prod.properties` (stdout logging, pool size `5`, graceful shutdown) |
| `CORS_ALLOWED_ORIGINS` | Optional | `http://localhost:3000,http://localhost:8080` | Comma-separated allowed browser origins for `/api/**` |
| `SPRINGDOC_ENABLED` | Optional | `true` locally / `false` in `prod` | Enables `/swagger-ui.html` and `/v3/api-docs` in production when set to `true` |

### Continuous Deployment on Render

- [render.yaml](render.yaml) configures a Docker Web Service (`healthCheckPath: /health`, `SPRING_PROFILES_ACTIVE=prod`) backed by an external Cloud MySQL 8.4 database (deployed on **Aiven MySQL**, connecting over TLS `sslMode=REQUIRED`).
- On every PR to `main`, GitHub Actions enforces [commit-check.yml](.github/workflows/commit-check.yml), [pr-title-check.yml](.github/workflows/pr-title-check.yml), [version-check.yml](.github/workflows/version-check.yml), [coverage.yml](.github/workflows/coverage.yml) (`100%` JaCoCo line/branch gate), and [sonarqube.yml](.github/workflows/sonarqube.yml).
- Merging or pushing to `main` triggers Render's **Auto-Deploy**, rebuilds [Dockerfile](Dockerfile), checks `GET /health` (`200 {"database":"UP","status":"UP"}`), and updates https://task-management-api-bza7.onrender.com.

## Database Schema & Production Note

Hibernate creates and updates the `users` and `tasks` tables on startup (`spring.jpa.hibernate.ddl-auto=${JPA_DDL_AUTO:update}` in [application.properties](src/main/resources/application.properties) and [application-prod.properties](src/main/resources/application-prod.properties)).

This is convenient for local development, **not** recommended for production because `ddl-auto=update` cannot safely track renames, drops, rollback history, or data backfills. In production, set `spring.jpa.hibernate.ddl-auto=validate` (or `none`) and manage schema changes explicitly with versioned SQL migrations such as **Flyway** or **Liquibase**.

### Tables & ER Diagram

```mermaid
erDiagram
    users ||--o{ tasks : "owns (user_id)"
    users {
        BIGINT id PK "AUTO_INCREMENT"
        VARCHAR name "VARCHAR(100), NOT NULL"
        VARCHAR email UK "VARCHAR(254), NOT NULL, UNIQUE"
    }
    tasks {
        BIGINT id PK "AUTO_INCREMENT"
        VARCHAR title "VARCHAR(100), NOT NULL"
        VARCHAR description "VARCHAR(500), NULL"
        ENUM status "TODO | IN_PROGRESS | DONE"
        BIGINT user_id FK "NOT NULL -> users.id"
        DATE due_date "NULL"
        ENUM priority "LOW | MEDIUM | HIGH"
    }
```

- **`users`**: `id` (`BIGINT AUTO_INCREMENT PK`), `name` (`VARCHAR(100) NOT NULL`), `email` (`VARCHAR(254) NOT NULL UNIQUE`)
- **`tasks`**: `id` (`BIGINT AUTO_INCREMENT PK`), `title` (`VARCHAR(100) NOT NULL`), `description` (`VARCHAR(500) NULL`), `status` (`ENUM('DONE','IN_PROGRESS','TODO') NOT NULL`), `user_id` (`BIGINT NOT NULL FK -> users(id)`), `due_date` (`DATE NULL`), `priority` (`ENUM('HIGH','LOW','MEDIUM') NOT NULL`)

### Inspect Tables & Live Data in Prisma Studio

[prisma/schema.prisma](prisma/schema.prisma) mirrors the Hibernate-managed MySQL schema (read/visual inspection only; Hibernate still owns schema DDL).

1. Add `PRISMA_DATABASE_URL` to your git-ignored `.env` (pointing to either **Aiven Cloud MySQL** or **local MySQL**):
   ```dotenv
   # Aiven Cloud MySQL:
   PRISMA_DATABASE_URL="mysql://avnadmin:<YOUR_AIVEN_PASSWORD>@mysql-2dd9a481-mayur-task-api-2026.c.aivencloud.com:18820/defaultdb?sslaccept=accept_invalid_certs"
   # Or local MySQL:
   # PRISMA_DATABASE_URL="mysql://taskuser:<YOUR_LOCAL_PASSWORD>@localhost:3306/taskdb"
   ```
2. Launch Prisma Studio in your browser (`http://localhost:5555`):
   ```bash
   npx --yes prisma@6 studio
   ```

## Troubleshooting

| Symptom / Error | Likely Cause | Fix |
|---|---|---|
| `Communications link failure` / `Connection refused` | MySQL server is not running or not listening on `localhost:3306` | Run `brew services start mysql` (or verify `lsof -nP -iTCP:3306`) |
| `Access denied for user 'taskuser'@'localhost'` | Wrong `DB_USERNAME`/`DB_PASSWORD` or missing grants | Verify the user/password in MySQL and `.env`, then re-run `GRANT ALL PRIVILEGES ON taskdb.* ...` and reload `.env` |
| `Unknown database 'taskdb'` | The target database has not been created yet | Run `CREATE DATABASE taskdb;` or check `DB_NAME` in `.env` |
| `Could not resolve placeholder 'DB_PASSWORD'` | `DB_PASSWORD` was not exported in the shell | Run `set -a; source .env; set +a` in the terminal where you launch Maven |
| `Failed to determine a suitable driver class` | `mysql-connector-j` is missing or `spring.datasource.url` is blank | Verify `com.mysql:mysql-connector-j` is in `pom.xml` and `spring.datasource.url` starts with `jdbc:mysql://` |

## Swagger UI & OpenAPI Docs

When running locally (or on Render with `SPRINGDOC_ENABLED=true`; disabled by default under the `prod` profile in [application-prod.properties](src/main/resources/application-prod.properties)), interactive API documentation is available at:

- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **OpenAPI 3.1 JSON:** http://localhost:8080/v3/api-docs
- **OpenAPI 3.1 YAML:** http://localhost:8080/v3/api-docs.yaml

Jakarta Bean Validation rules (`required`, `maxLength`, `format`, `pattern`) are reflected automatically in the Swagger UI request schemas.

## Project Structure

```text
task-management-api/
├── .github/workflows/                   # Commit, PR title, version check, 100% coverage & SonarQube CI
├── docs/
│   ├── design-patterns.md               # Verification & documentation of the 6 core design patterns
│   └── solid-audit.md                   # SOLID audit report
├── pom.xml
├── Dockerfile
├── Dockerfile.studio
├── Dockerfile.studio.dockerignore
├── docker-compose.yml
├── .dockerignore
├── render.yaml
├── .env.example
├── README.md
├── MASTER_GUIDE.md
├── mvnw / mvnw.cmd
├── postman/
│   └── Task-Management-API.postman_collection.json
├── prisma/
│   └── schema.prisma                      # Mirrors MySQL schema for Prisma Studio inspection
└── src/main/
    ├── java/com/taskmanager/
    │   ├── TaskManagerApplication.java
    │   ├── config/              # WebCorsConfig
    │   ├── controller/          # UserController, TaskController, HealthController
    │   ├── dto/
    │   │   ├── request/         # PatchRequest & Create/Update/Patch request records
    │   │   └── response/        # UserResponse, TaskResponse
    │   ├── exception/
    │   │   ├── GlobalExceptionHandler.java
    │   │   └── unchecked/       # ApiException, BadRequestException, ResourceNotFoundException, EmailConflictException, UserTaskConflictException
    │   ├── mapper/              # UserMapper, TaskMapper
    │   ├── model/               # User (@Entity), Task (@Entity), TaskStatus, TaskPriority, TaskSort, EnumLabel
    │   ├── repository/          # UserRepository, TaskRepository (+ Custom/Impl), TaskOwnershipQuery, TaskSpecifications, TaskSortStrategy impls
    │   └── service/             # UserService, TaskService, UserLookup, TaskDueDateValidator, DatabaseHealthService
    └── resources/
        ├── application.properties
        ├── application-prod.properties
        └── static/
            └── index.html           # Built-in Web UI served at /
src/test/
├── java/com/taskmanager/
│   ├── config/                             # @Tag("unit") WebCorsConfigTest
│   ├── controller/                         # @Tag("slice") @WebMvcTest tests
│   ├── dto/request/                        # @Tag("unit") PatchRequestTest
│   ├── exception/                          # @Tag("unit") GlobalExceptionHandlerTest
│   ├── integration/                        # @Tag("integration") full-app tests
│   ├── mapper/                             # @Tag("unit") mapper tests
│   ├── model/                              # @Tag("unit") TaskTest, TaskSortTest
│   ├── repository/                         # @Tag("slice") @DataJpaTest & unit TaskRepositoryImplTest
│   ├── service/                            # @Tag("unit") service, health, lookup & due-date validator tests
│   └── testsupport/                        # Shared immutable test fixtures & fixed clock
└── resources/
    └── application-test.properties         # H2 in-memory MySQL mode (@ActiveProfiles("test"))
```

## API Overview

Base URL: `http://localhost:8080`

### Health Check

| Method | Endpoint | Success | Error | Response Body |
|---|---|---|---|---|
| `GET` | `/health` | `200 OK` | `503 Service Unavailable` | `{"status":"UP","database":"UP"}` / `{"status":"DOWN","database":"DOWN"}` |

### Users

| Method | Endpoint | Success | Response Body |
|---|---|---|---|
| `POST` | `/api/users` | `201 Created` | `UserResponse` (`id`, `name`, `email`) |
| `GET` | `/api/users` | `200 OK` | `List<UserResponse>` |
| `GET` | `/api/users/{id}` | `200 OK` | `UserResponse` |
| `PUT` | `/api/users/{id}` | `200 OK` | `UserResponse` |
| `PATCH` | `/api/users/{id}` | `200 OK` | `UserResponse` (partial update; at least one field required) |
| `DELETE` | `/api/users/{id}` | `204 No Content` | Empty body |

Create or replace a user (`POST` / `PUT`), or partially update (`PATCH` with `name` and/or `email`):

```json
{
  "name": "Mayur",
  "email": "mayur@example.com"
}
```

### Tasks

| Method | Endpoint | Success | Response Body |
|---|---|---|---|
| `POST` | `/api/tasks` | `201 Created` | `TaskResponse` (`id`, `title`, `description`, `status`, `userId`, `dueDate`, `priority`, `overdue`) |
| `GET` | `/api/tasks` | `200 OK` | `List<TaskResponse>` |
| `GET` | `/api/tasks/{id}` | `200 OK` | `TaskResponse` |
| `PUT` | `/api/tasks/{id}` | `200 OK` | `TaskResponse` |
| `PATCH` | `/api/tasks/{id}` | `200 OK` | `TaskResponse` (partial update; at least one field required) |
| `DELETE` | `/api/tasks/{id}` | `204 No Content` | Empty body |

Create a task:

```json
{
  "title": "Write README",
  "description": "Document the API",
  "status": "TODO",
  "userId": 1,
  "dueDate": "2026-12-20",
  "priority": "HIGH"
}
```

- On `POST /api/tasks`, `description`, `status`, `dueDate`, and `priority` are optional (`status` defaults to `TODO`; `priority` defaults to `MEDIUM`).
- On `PUT /api/tasks/{id}`, `status` is **required** (`@NotNull`); `description` and `dueDate` are optional (can be cleared to `null`); omitted `priority` defaults to `MEDIUM`; and `userId` can reassign the task to another existing user.
- On `PATCH /api/tasks/{id}`, only non-null fields are updated (`null` leaves the stored value unchanged); at least one field must be provided.
- `overdue` is a computed boolean returned in responses (`dueDate != null`, `dueDate < today`, and `status != DONE`) and is never stored as a database column.

### Task Statuses

- `TODO`
- `IN_PROGRESS`
- `DONE`

### Task Priorities

- `LOW`
- `MEDIUM` *(default when omitted)*
- `HIGH`

*(Enum values are case-sensitive in API JSON/query parameters.)*

### Filtering & Sorting Tasks

| Query | Example | Result |
|---|---|---|
| All tasks | `GET /api/tasks` | All stored tasks (ordered by `id` ascending) |
| Status | `GET /api/tasks?status=DONE` | Tasks with `DONE` status |
| User | `GET /api/tasks?userId=1` | Tasks belonging to user `1` |
| Priority | `GET /api/tasks?priority=HIGH` | Tasks with `HIGH` priority |
| Overdue | `GET /api/tasks?overdue=true` | Only overdue tasks (`false` for non-overdue) |
| Sort by priority | `GET /api/tasks?sort=priority` | Sorted `HIGH` → `MEDIUM` → `LOW` via SQL `CASE` |
| Sort by due date | `GET /api/tasks?sort=dueDate` | Soonest `dueDate` first; tasks without `dueDate` last |
| Combined | `GET /api/tasks?status=TODO&userId=1&priority=HIGH&sort=dueDate` | Filters and sort combined in one SQL query |

- Empty query params (`?status=&userId=&priority=&sort=`) are treated as omitted.
- Unknown `userId` values or valid combinations with no matches return `200 OK` with `[]`.
- Invalid `status`, `priority`, `overdue`, or non-numeric `userId` values return `400 Bad Request` (listing valid enum values where applicable).
- Invalid `sort` values return `400 Bad Request` with `"sort must be priority or dueDate"`.

## Request Validation

### User (`CreateUserRequest` / `UpdateUserRequest` / `PatchUserRequest`)

| Field | Required (`POST`/`PUT`) | Required (`PATCH`) | Rules |
|---|---|---|---|
| `name` | Yes (`@NotBlank`) | Optional | Max `100` characters (checked before trimming), must contain at least one Unicode letter (`\p{L}`); leading/trailing spaces are trimmed when stored |
| `email` | Yes (`@NotBlank`) | Optional | Valid email format (`@Email`, non-blank, no surrounding spaces), max `254` characters, unique case-insensitively |

### Task (`CreateTaskRequest` / `UpdateTaskRequest` / `PatchTaskRequest`)

| Field | Required (`POST`) | Required (`PUT`) | Required (`PATCH`) | Rules |
|---|---|---|---|---|
| `title` | Yes (`@NotBlank`) | Yes (`@NotBlank`) | Optional | Non-blank when provided (`PATCH` uses `@Pattern`), max `100` characters |
| `description` | No | No | Optional | Optional (`null` or empty allowed); max `500` characters when provided |
| `status` | Optional (defaults to `TODO`) | Yes (`@NotNull`) | Optional | Must be `TODO`, `IN_PROGRESS`, or `DONE` |
| `userId` | Yes (`@NotNull`) | Yes (`@NotNull`) | Optional | Must reference an existing user |
| `dueDate` | No | No | Optional | ISO format `yyyy-MM-dd`; must not be in the past on `POST`, or on `PUT`/`PATCH` when changed from the stored `dueDate` (today is allowed) |
| `priority` | No (defaults to `MEDIUM`) | No (defaults to `MEDIUM`) | Optional | Must be `LOW`, `MEDIUM`, or `HIGH` |

On `PATCH /api/users/{id}` and `PATCH /api/tasks/{id}`, sending an all-null or `{}` body returns `400 Bad Request` with `"At least one field must be provided"`.

## Business Rules

- A task cannot be created, replaced, or reassigned unless its `userId` identifies an existing user (`404 Not Found`)
- Updating or patching a user checks `404` for the user ID first, and allows keeping the user's own email (case-insensitively) without triggering a `409` conflict
- Creating, updating, or patching a user with an email already used by another user (case-insensitive) returns `409 Conflict`
- Concurrent duplicate-email race conditions caught by the database `UNIQUE` constraint return `409 Conflict` without leaking SQL details
- A user cannot be deleted while any task references that user's ID (`409 Conflict`)
- On `PUT` and `PATCH`, editing other fields of an already-overdue task is allowed as long as `dueDate` is omitted (`PATCH`) or kept equal to the stored `dueDate`
- A task with status `DONE` never reports `overdue: true`
- Bean validation (`400`) runs before service lookups (`404` / `409`)

## Error Responses

Validation errors (`@Valid`):

```json
{
  "status": 400,
  "message": "Validation failed",
  "errors": {
    "title": "title is required"
  }
}
```

Other API errors (`404`, `409`, `400`, `405`, `415`):

```json
{
  "status": 404,
  "message": "Task 99 not found"
}
```

- Malformed JSON, missing request bodies, invalid `dueDate` formats (expected `yyyy-MM-dd`), and invalid `status` / `priority` enum values in JSON bodies return `400 Bad Request` with descriptive messages.
- Invalid path/query parameter types (e.g. `/api/users/abc`, `?status=FINISHED`, `?priority=URGENT`) or invalid `sort` values return `400 Bad Request`.
- Unsupported HTTP methods (e.g. `PATCH /api/users` on the collection path) return `405 Method Not Allowed`, and unsupported `Content-Type` headers return `415 Unsupported Media Type`.
- Database constraint violations (`DataIntegrityViolationException`) return `409 Conflict` with `"Request conflicts with existing data"`.
- Runtime database outages (`DataAccessResourceFailureException`, `CannotCreateTransactionException`) return `503 Service Unavailable` with `"Database is temporarily unavailable"`.
- Unexpected server failures return `500 Internal Server Error`.

## Example Requests

Create a user:

```bash
curl -X POST http://localhost:8080/api/users \
  -H 'Content-Type: application/json' \
  -d '{"name":"Mayur","email":"mayur@example.com"}'
```

Create a task:

```bash
curl -X POST http://localhost:8080/api/tasks \
  -H 'Content-Type: application/json' \
  -d '{"title":"Write README","description":"Document the API","status":"TODO","userId":1,"dueDate":"2026-12-20","priority":"HIGH"}'
```

List / filter / sort tasks:

```bash
curl 'http://localhost:8080/api/tasks'
curl 'http://localhost:8080/api/tasks?status=TODO&userId=1&priority=HIGH&sort=dueDate'
```

Partially update a task (`PATCH`) or replace (`PUT`):

```bash
curl -X PATCH http://localhost:8080/api/tasks/1 \
  -H 'Content-Type: application/json' \
  -d '{"status":"IN_PROGRESS"}'

curl -X PUT http://localhost:8080/api/tasks/1 \
  -H 'Content-Type: application/json' \
  -d '{"title":"Write README","description":"Completed","status":"DONE","userId":1,"dueDate":"2026-12-20","priority":"HIGH"}'
```

Delete a task, then its user:

```bash
curl -X DELETE http://localhost:8080/api/tasks/1
curl -X DELETE http://localhost:8080/api/users/1
```

## Postman

### Option 1: Postman Desktop Runner
1. Import [postman/Task-Management-API.postman_collection.json](postman/Task-Management-API.postman_collection.json) into Postman.
2. Set the `baseUrl` collection variable to `http://localhost:8080` (for local `./mvnw spring-boot:run`) or `https://task-management-api-bza7.onrender.com` (for Render).
3. Run the **entire collection** in order using the Collection Runner.

### Option 2: Newman CLI
```bash
npx --yes newman run postman/Task-Management-API.postman_collection.json \
  --env-var "baseUrl=https://task-management-api-bza7.onrender.com" \
  --delay-request 100
```

The collection contains **140 requests** across 4 folders:
- **1. Users - Main & Edge Cases** (16 requests): create, whitespace trimming & Unicode letters, 100/254 boundary lengths, list, get, `PUT`/`PATCH` (including email case changes), delete without tasks, verify `404`.
- **2. Tasks - Main & Edge Cases** (40 requests): omitted/null status & priority defaults, explicit statuses & boundaries, filter by status/user/priority/overdue/empty/unknown user, `dueDate` rules, `priority` & `dueDate` sorting, combined filters, `PUT`/`PATCH` updates.
- **3. Error & Validation Cases** (65 requests): `400` validation, boundary overflows, malformed/empty JSON, invalid dates/enums/`sort`, `{}` `PATCH` bodies, `405` unsupported methods, `415` `text/plain`, `404` missing resources/routes, `409` duplicate email & delete-user-with-tasks conflict.
- **4. Cleanup & Verification** (19 requests): deletes all test tasks before their owners and verifies `404` afterward.

## Testing

The project has **148 automated JUnit test executions** across **121 test methods** in **19 test classes** (plus [TestFixtures.java](src/test/java/com/taskmanager/testsupport/TestFixtures.java) shared helpers) organized by the testing pyramid using JUnit `@Tag`:

- **Unit tests (`@Tag("unit")`):** **98** executions across **74** test methods (13 files)
- **Slice tests (`@Tag("slice")`):** **40** executions across **39** test methods (5 files: `31` WebMvc executions across `30` methods + `9` DataJpa executions/methods)
- **Integration tests (`@Tag("integration")`):** **10** executions across **8** test methods (1 file)
- **Total automated tests:** **148** executions across **121** test methods (`100.0%` line, `100.0%` branch, and `100.0%` method coverage across `35` classes; `393/393` lines, `82/82` branches, `149/149` methods)

### Test Count Breakdown by File

| Test File | Type / Tag | Methods (Executions) | What It Covers |
|---|---|---:|---|
| `src/test/java/com/taskmanager/service/UserServiceTest.java` | Unit (`@Tag("unit")`, Mockito) | 17 (17) | User CRUD, partial `PATCH`, case-insensitive email conflicts, delete-with-tasks conflict, `never().save` checks |
| `src/test/java/com/taskmanager/service/TaskServiceTest.java` | Unit (`@Tag("unit")`, Mockito) | 20 (24) | Task CRUD, parameterized search/sort validation, fixed-`Clock` due-date checks, preserving past dates on `PUT`/`PATCH`, `PATCH` fields |
| `src/test/java/com/taskmanager/service/UserLookupTest.java` | Unit (`@Tag("unit")`, Mockito) | 2 (2) | Shared user lookup and `404` missing-user exception (`UserLookup`) |
| `src/test/java/com/taskmanager/service/TaskDueDateValidatorTest.java` | Unit (`@Tag("unit")`, plain JUnit) | 2 (5) | Parameterized fixed-`Clock` due-date validation (`validateNotPast`) |
| `src/test/java/com/taskmanager/service/DatabaseHealthServiceTest.java` | Unit (`@Tag("unit")`, Mockito) | 3 (3) | JDBC `Connection.isValid` health check (`true`, `false`, `SQLException` -> `false`) |
| `src/test/java/com/taskmanager/config/WebCorsConfigTest.java` | Unit (`@Tag("unit")`, Mockito) | 2 (2) | Externalized CORS origin normalization and blank-list skipping |
| `src/test/java/com/taskmanager/dto/request/PatchRequestTest.java` | Unit (`@Tag("unit")`, JUnit + Mockito) | 3 (3) | Reflection `changedFields()`, `requireChangedFields()` empty-body `400` guard, accessor failure handling |
| `src/test/java/com/taskmanager/model/TaskTest.java` | Unit (`@Tag("unit")`, plain JUnit) | 2 (5) | Parameterized `isOverdue(today)` boundaries and `effectivePriority()` fallback |
| `src/test/java/com/taskmanager/model/TaskSortTest.java` | Unit (`@Tag("unit")`, plain JUnit) | 3 (5) | Parameterized query param parsing (`TaskSort.fromQueryParam`), null/empty handling, invalid sort error |
| `src/test/java/com/taskmanager/mapper/TaskMapperTest.java` | Unit (`@Tag("unit")`, plain JUnit) | 7 (7) | `TODO`/`MEDIUM` defaults, `PUT`/`PATCH` mapping, legacy null-priority fallback, response list conversion |
| `src/test/java/com/taskmanager/mapper/UserMapperTest.java` | Unit (`@Tag("unit")`, plain JUnit) | 4 (5) | Whitespace trimming on create/update/parameterized `PATCH`, DTO conversions |
| `src/test/java/com/taskmanager/repository/TaskRepositoryImplTest.java` | Unit (`@Tag("unit")`, Mockito) | 1 (1) | Startup guard failing when a `TaskSortStrategy` is missing for a `TaskSort` value |
| `src/test/java/com/taskmanager/exception/GlobalExceptionHandlerTest.java` | Unit (`@Tag("unit")`, plain JUnit) | 8 (19) | Direct checks of every `@ExceptionHandler`, validation error merging, date/enum/`EnumLabel` unreadable messages, type mismatch, `409` DB conflict, `503` DB failure, `500` catch-all |
| `src/test/java/com/taskmanager/controller/HealthControllerWebMvcTest.java` | Slice (`@Tag("slice")`, `@WebMvcTest`) | 2 (2) | `/health` endpoint (`200 UP` vs `503 DOWN`) |
| `src/test/java/com/taskmanager/controller/UserControllerWebMvcTest.java` | Slice (`@Tag("slice")`, `@WebMvcTest`) | 14 (14) | All `/api/users` endpoints (`200`/`201`/`204`), `@Valid` errors, bad ID (`400`/`404`), malformed JSON (`400`), `405`, `409`, `415` |
| `src/test/java/com/taskmanager/controller/TaskControllerWebMvcTest.java` | Slice (`@Tag("slice")`, `@WebMvcTest`) | 14 (15) | All `/api/tasks` endpoints (`200`/`201`/`204`), `@Valid` errors, invalid query/date/enum (`400`), bad ID (`400`/`404`), query forwarding, CORS preflight |
| `src/test/java/com/taskmanager/repository/UserRepositoryDataJpaTest.java` | Slice (`@Tag("slice")`, `@DataJpaTest`) | 2 (2) | Generated IDs, `findByEmailIgnoreCase`, unique email constraint enforcement |
| `src/test/java/com/taskmanager/repository/TaskRepositoryDataJpaTest.java` | Slice (`@Tag("slice")`, `@DataJpaTest`) | 7 (7) | `existsByUserId`, owner FK enforcement, filter combinations, `priority`/`dueDate` DB sorting, single-query `JOIN FETCH` owner fetch, full `isOverdue` matrix parity |
| `src/test/java/com/taskmanager/integration/TaskManagementIntegrationTest.java` | Integration (`@Tag("integration")`, `@SpringBootTest`) | 8 (10) | Full HTTP CRUD + search/sort + delete conflict lifecycle, fixed-`Clock` due-date & `overdue` lifecycle, delete twice `404`, update after delete `404`, `POST`/`PUT`/`PATCH` case email `409`, re-create after delete `201`, `/health` `UP`, frontend `/` (`index.html`) |
| **Total** | **3 layers (`19` test classes)** | **121 (148)** | **98 unit + 40 slice + 10 integration executions** |

### Layer Overview

| Layer / Tag | Package(s) | What It Covers |
|---|---|---|
| `@Tag("unit")` | `config/`, `service/`, `mapper/`, `dto/`, `model/`, `repository/`, `exception/` | Fast isolated JUnit 5 + Mockito tests (`UserServiceTest`, `TaskServiceTest`, `UserLookupTest`, `DatabaseHealthServiceTest`, `WebCorsConfigTest`, `TaskRepositoryImplTest`, `PatchRequestTest`) and plain JUnit tests (`TaskDueDateValidatorTest`, `UserMapperTest`, `TaskMapperTest`, `TaskTest`, `TaskSortTest`, `GlobalExceptionHandlerTest`) using a fixed `Clock`. |
| `@Tag("slice")` | `controller/`, `repository/` | `@WebMvcTest` HTTP/validation/CORS/error slices (`HealthControllerWebMvcTest`, `UserControllerWebMvcTest`, `TaskControllerWebMvcTest`) with `@MockitoBean`, and `@DataJpaTest` repository slices (`UserRepositoryDataJpaTest`, `TaskRepositoryDataJpaTest`) against H2 in MySQL mode. |
| `@Tag("integration")` | `integration/` (`*IntegrationTest`) | `@SpringBootTest` + `@AutoConfigureMockMvc` end-to-end HTTP flows against H2 (`TaskManagementIntegrationTest`) with a fixed `Clock` test configuration and no MySQL or `.env` required. |

### Naming Convention & Rules
- Test methods use `should<ExpectedBehavior>_when<Condition>` (for example `shouldThrowNotFound_whenGetByIdMissing`).
- Every test follows **Arrange / Act / Assert**, focuses on a single behavior with meaningful assertions, and creates fresh objects in `@BeforeEach` (no shared mutable state and no `data/` or `logs/` output).

### Running Tests

```bash
mvn test
mvn verify
mvn clean verify
mvn test -Dtest=TaskServiceTest
mvn test -Dgroups=unit
```

*(Java 21 / Surefire note: `pom.xml` sets `<java.version>21</java.version>` and configures `maven-surefire-plugin` with `@{argLine} -javaagent:...mockito-core-...jar` so Mockito works cleanly alongside the JaCoCo agent even on newer local JDKs such as JDK 27.)*

### Reading the JaCoCo Coverage Report
1. Run `mvn test` or `mvn clean verify`.
2. Open `target/site/jacoco/index.html` in a browser.
3. Metric meanings:
   - **Line coverage:** percentage of executable source lines executed.
   - **Branch coverage:** percentage of decision outcomes (`if`/`else`, ternaries, `&&`/`||`, `switch`) taken in both directions.
   - **Method coverage:** percentage of methods entered.
   - **Colors:** **Green** = fully covered, **Yellow** = partially covered (some branches missed), **Red** = missed/uncovered.

### Coverage Gate, Exclusions & Quality Note
- **Minimum requirement:** `mvn verify` enforces **100% LINE coverage and 100% BRANCH coverage** (`COVEREDRATIO >= 1.00` at `BUNDLE` level) and fails the build if either drops below 100%.
- **Exclusions:**
  - `com/taskmanager/TaskManagerApplication.class`: application `main()` entry-point and pure `@Bean Clock` wiring with no business logic.
- **Coverage is not quality:** 100% coverage proves lines and branches ran, not that assertions verify behavior. Always write explicit assertions for status codes, JSON fields, exception types/messages, and repository interactions.

### Adding a New Test & Database Note
- Pick the matching layer (`unit`, `slice`, or `integration`), tag the class with `@Tag(...)`, use helpers from `src/test/java/com/taskmanager/testsupport/TestFixtures.java`, activate `@ActiveProfiles("test")` for any Spring test, and verify with `mvn clean verify`.
- Tests run against **H2 in MySQL mode** (`src/test/resources/application-test.properties`) for speed and zero external setup. H2 can behave slightly differently from real MySQL 8/9 (for example DDL/collation/function quirks); using **Testcontainers** with a real MySQL container is a natural future improvement.

## Limitations

- There is no authentication or authorization
- List endpoints do not support pagination
- A field cannot be cleared (set back to `null`) through `PATCH`; `null` means "leave unchanged" (use `PUT` to clear optional fields such as `description` or `dueDate`)
