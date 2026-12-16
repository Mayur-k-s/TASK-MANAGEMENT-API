# Task Management API

[![Coverage](https://github.com/Mayur-k-s/TASK-MANAGEMENT-API/actions/workflows/coverage.yml/badge.svg)](https://github.com/Mayur-k-s/TASK-MANAGEMENT-API/actions/workflows/coverage.yml)
[![SonarQube](https://github.com/Mayur-k-s/TASK-MANAGEMENT-API/actions/workflows/sonarqube.yml/badge.svg)](https://github.com/Mayur-k-s/TASK-MANAGEMENT-API/actions/workflows/sonarqube.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4.1.2](https://img.shields.io/badge/Spring%20Boot-4.1.2-brightgreen)
![Coverage 100%](https://img.shields.io/badge/Coverage-100%25%20Line%20%26%20Branch-brightgreen)
![License: Unspecified](https://img.shields.io/badge/License-Unspecified-lightgrey)

A Spring Boot REST API and built-in web console for managing users and tasks in **MySQL** using **Spring Data JPA**, packaged with multi-stage **Docker**, verified at **100% JaCoCo line and branch coverage**, and deployed on **Render** backed by **Aiven Cloud MySQL**.

- **Live Deployment:** https://task-management-api-bza7.onrender.com (Web UI at `/`, `/health`, `/api/users`, `/api/tasks`)

## Table of Contents

1. [About the Project](#about-the-project)
2. [Features](#features)
3. [Tech Stack and Tools](#tech-stack-and-tools)
4. [Architecture and Technical Flow](#architecture-and-technical-flow)
5. [Project Structure](#project-structure)
6. [API Documentation](#api-documentation)
7. [Database](#database)
8. [Design Principles and Patterns](#design-principles-and-patterns)
9. [Testing and Code Coverage](#testing-and-code-coverage)
10. [Docker](#docker)
11. [How to Run the Project](#how-to-run-the-project)
12. [Ports and URLs Reference](#ports-and-urls-reference)
13. [CI (Continuous Integration)](#ci-continuous-integration)
14. [CD and Deployment](#cd-and-deployment)
15. [Security and Configuration Notes](#security-and-configuration-notes)
16. [Troubleshooting](#troubleshooting)
17. [Future Improvements / Roadmap](#future-improvements--roadmap)
18. [Contributing, License, and Author](#contributing-license-and-author)

---

## About the Project

**Task Management API** solves the problem of tracking users and their assigned tasks with clean validation, relational integrity, dynamic filtering/sorting, and deterministic overdue detection across local and cloud environments.

- **Who it is for:** Backend engineers, frontend/API consumers, and reviewers studying clean Spring Boot layered design, JPA Criteria queries, 100% test/coverage enforcement, Docker multi-stage packaging, and automated CI/CD.
- **Core idea:** Every task belongs to an existing user (`user_id` foreign key). Controllers handle HTTP requests using validated Java `record` DTOs, services enforce domain rules using an injectable `Clock`, mappers isolate JPA entities from JSON contracts, and dynamic repository filters push `status`, `userId`, `priority`, `overdue`, and SQL sorting directly into MySQL in a single query.

---

## Features

### Implemented Features

- **User Management (`/api/users`):**
  - Full CRUD (`POST`, `GET` all, `GET` by ID, `PUT`, `PATCH`, `DELETE`).
  - Automatic trimming of leading/trailing whitespace on `name` while enforcing pre-trim max length (`100`) and at least one Unicode letter (`\p{L}`).
  - Case-insensitive email uniqueness enforced in both `UserService` and MySQL `UNIQUE` index (`409 Conflict` on conflicts, allowing a user to keep/re-case their own email).
  - Referential delete protection: deleting a user who still owns tasks returns `409 Conflict`.
- **Task Management (`/api/tasks`):**
  - Full CRUD (`POST`, `GET` list, `GET` by ID, `PUT`, `PATCH`, `DELETE`).
  - Sensible creation defaults (`status` -> `TODO`, `priority` -> `MEDIUM`) and `PUT` replacement defaults (`priority` -> `MEDIUM`, nullable `description` and `dueDate` can be cleared).
  - Strict `PATCH` guard: rejects all-null or `{}` bodies with `400 Bad Request` (`"At least one field must be provided"`).
  - User existence validation on task creation, replacement, and owner reassignment (`404 Not Found` if `userId` does not exist).
- **Filtering, Sorting, and Due-Date Rules:**
  - Dynamic `GET /api/tasks` filtering by `status` (`TODO`, `IN_PROGRESS`, `DONE`), `userId`, `priority` (`LOW`, `MEDIUM`, `HIGH`), and computed `overdue` (`true`/`false`).
  - Database-side sorting via `?sort=priority` (`HIGH` -> `MEDIUM` -> `LOW` SQL `CASE`) or `?sort=dueDate` (soonest first, `NULL` due dates last), defaulting to `id` ascending.
  - `JOIN FETCH` (`TaskRepositoryImpl`) and `@EntityGraph` (`TaskRepository.findById`) prevent N+1 SQL queries.
  - Due-date scheduling check rejects past dates on create and when changed on update/patch, while permitting updates to existing overdue tasks when keeping their stored `dueDate`.
- **Validation and Error Handling:**
  - Bean Validation (`@Valid`) aggregating field errors in `GlobalExceptionHandler`.
  - Structured JSON errors (`status`, `message`, optional `errors` map) covering `400`, `404`, `405`, `409`, `415`, `500`, and `503`.
  - Dynamic enum error messages using `@EnumLabel` + `isEnum()`, plus explicit date format hints (`yyyy-MM-dd`).
- **Health Check & Built-in Web Frontend:**
  - `GET /health` executes `Connection.isValid(2)` against the active JDBC `DataSource` (`200 UP` vs `503 DOWN`).
  - Static frontend served at `/` ([index.html](src/main/resources/static/index.html)) to manage users/tasks, test `PUT`/`PATCH`/`{}`, filter/sort tasks, check `/health`, and view live JSON responses.
- **API Docs & Collection:**
  - SpringDoc OpenAPI 3.1 + Swagger UI (`/swagger-ui.html`, `/v3/api-docs`), configurable via `SPRINGDOC_ENABLED`.
  - Ready-to-run Postman collection ([Task-Management-API.postman_collection.json](postman/Task-Management-API.postman_collection.json)) with `140` requests across 4 folders.

### Explicitly Not Implemented

- **Pagination & Sorting by arbitrary fields:** `GET /api/tasks` and `GET /api/users` return unpaginated `List<...>` responses (`sort` only supports `priority` or `dueDate`). *(Not implemented)*
- **Authentication & Authorization (Spring Security / JWT):** All endpoints are public; browser access is governed only by CORS (`CORS_ALLOWED_ORIGINS`). *(Not implemented)*
- **Lombok:** DTOs use native Java `record`s and entities use explicit constructors/getters/setters. *(Not implemented)*
- **Database Schema Migrations (Flyway / Liquibase):** Schema creation/updates rely on Hibernate `ddl-auto=${JPA_DDL_AUTO:update}`. *(Not implemented)*
- **Automated Soft Deletes / Auditing Columns:** Deletes remove rows permanently (`DELETE FROM ...`). *(Not implemented)*

---

## Tech Stack and Tools

| Tool / Library | Version | Why It Is Used |
|---|---|---|
| **Java** | `21` (LTS) | Core language (`<java.version>21</java.version>`), records, sealed interfaces, pattern matching |
| **Spring Boot** | `4.1.2` | Auto-configuration, embedded Tomcat, externalized profiles (`default`, `prod`, `test`) |
| **Spring WebMVC** | `7.0.10` | REST controllers (`@RestController`), `@RestControllerAdvice`, CORS registry, static UI serving |
| **Spring Data JPA** | `4.1.2` | Repository abstractions, derived queries (`findByEmailIgnoreCase`), custom Criteria integration |
| **Hibernate ORM** | `7.4.13.Final` | JPA entity persistence, `@Enumerated(EnumType.STRING)`, Criteria `JOIN FETCH` queries |
| **Hibernate Validator** | `9.1.5.Final` | Jakarta Bean Validation (`@Valid`, `@NotBlank`, `@Size`, `@Email`, `@Pattern`, `@NotNull`) |
| **HikariCP** | `7.0.2` | Production JDBC connection pool (`taskapi-pool`, configurable max pool size `10` local / `5` prod) |
| **Jackson 3 (`tools.jackson`)** | `3.1.7` | JSON serialization/deserialization (`jackson-databind`) and `@JsonFormat` date parsing |
| **MySQL & Driver** | Server `8.4` / `mysql-connector-j` `9.7.0` | Primary relational database (local MySQL / Compose `mysql:8.4` / Aiven Cloud MySQL 8.4) |
| **H2 Database** | `2.4.240` | In-memory database in `MODE=MySQL` for fast, self-contained Maven/CI tests (`test` scope) |
| **SpringDoc OpenAPI** | `3.2.1` | Generates OpenAPI 3.1 specs (`/v3/api-docs`) and serves interactive Swagger UI (`/swagger-ui.html`) |
| **Lombok** | *Not implemented* | Intentionally omitted; uses Java `record` DTOs and explicit entity constructors/accessors |
| **Maven & Wrapper** | Maven `3.9.12` / Wrapper `3.3.4` | Dependency management, build lifecycle, and `./mvnw` local/Docker parity |
| **JUnit Jupiter** | `6.0.3` | Unit, slice, and integration tests using `@Tag`, `@Nested`, `@ParameterizedTest` |
| **Mockito** | `5.23.0` | Isolated unit-test mocking with `-javaagent` configured in `maven-surefire-plugin` |
| **JaCoCo** | `0.8.16` | Measures line/branch coverage and enforces `100%` `LINE` and `BRANCH` minimum during `verify` |
| **Docker & Compose** | Multi-stage `Dockerfile` / Compose | Containerizes API, `mysql:8.4`, and Prisma Studio (`node:22-bookworm-slim`) |
| **Prisma Studio** | CLI `6.19.3` (Node `22`) | Visual database table/row inspector configured in [prisma/schema.prisma](prisma/schema.prisma) and [Dockerfile.studio](Dockerfile.studio) |
| **GitHub Actions & SonarCloud** | 5 workflows / `sonar-maven-plugin` `5.1.0.4751` | Enforces commit/PR/version rules, 100% test coverage, and SonarCloud static quality gate |
| **Render** | Web Service (`render.yaml`) | Hosts the Dockerized Spring Boot API with `/health` monitoring and auto-deploy on `main` |
| **Postman** | Collection v2.1 (`140` requests) | End-to-end API regression suite covering happy paths, edge cases, errors, and cleanup |

---

## Architecture and Technical Flow

### 1. High-Level System Architecture

```mermaid
flowchart LR
    CLIENT["Clients: Web UI (/), Postman, curl, Frontend Apps"] -->|"HTTPS / JSON"| RENDER["Render Web Service (Docker / $PORT)"]
    RENDER -->|"Spring Boot App (prod profile)"| APP["Task Management API"]
    APP -->|"JDBC + TLS (sslMode=REQUIRED)"| AIVEN["Aiven Cloud MySQL 8.4 (defaultdb)"]

    LOCALCLIENT["Local Browser / curl (localhost:8080)"] -->|"HTTP"| COMPOSEAPI["Compose api container (8080)"]
    COMPOSEAPI -->|"Internal Docker Network (db:3306)"| COMPOSEDB["Compose db container (mysql:8.4 / host 3307)"]
    STUDIO["Prisma Studio (localhost:5555)"] -->|"MySQL Inspection (db:3306)"| COMPOSEDB

    TESTS["Maven Tests (./mvnw clean verify)"] -->|"application-test.properties"| H2["In-Memory H2 (MODE=MySQL)"]
```

### 2. Layered Architecture

```mermaid
flowchart TD
    HTTP["Incoming HTTP Request"] --> WEB["Web Layer: Tomcat (0.0.0.0:PORT) -> WebCorsConfig -> Jackson 3 & @Valid"]
    WEB -->|"Valid DTO / Params"| CTRL["Controllers: HealthController, UserController, TaskController"]
    WEB -.->|"Malformed JSON / Validation / Type Mismatch"| ADVICE["GlobalExceptionHandler (@RestControllerAdvice)"]

    CTRL -->|"Calls @Transactional methods"| SVC["Services: UserService, TaskService, DatabaseHealthService, UserLookup, TaskDueDateValidator"]
    SVC <-->|"Converts Entity <-> DTO"| MAP["Mappers: UserMapper, TaskMapper"]
    SVC -->|"Calls repository contracts"| REPO["Repositories: UserRepository, TaskRepository (+ Custom / Impl), TaskOwnershipQuery, TaskSpecifications, TaskSortStrategy"]
    REPO -->|"HikariCP + Hibernate ORM"| DB["MySQL Database (users, tasks)"]

    SVC -.->|"Throws ApiException subclasses"| ADVICE
    DB -.->|"SQL Conflict (409) / Connection Error (503)"| ADVICE
    ADVICE -->|"JSON Error Response"| OUT["HTTP JSON Response"]
    CTRL -->|"200 / 201 / 204 / 503"| OUT
```

### 3. Sequence Diagram — Creating a Task (`POST /api/tasks`)

```mermaid
sequenceDiagram
    autonumber
    actor C as Client
    participant MVC as DispatcherServlet / @Valid
    participant TC as TaskController
    participant TS as TaskService
    participant VAL as TaskDueDateValidator
    participant UL as UserLookup
    participant UR as UserRepository
    participant TM as TaskMapper
    participant TR as TaskRepository
    participant DB as MySQL

    C->>MVC: POST /api/tasks (JSON CreateTaskRequest)
    MVC->>MVC: Deserialize JSON + validate @NotBlank/@Size/@NotNull
    alt Bean validation fails
        MVC-->>C: 400 Bad Request {"status":400,"message":"Validation failed","errors":{...}}
    else Valid request
        MVC->>TC: create(CreateTaskRequest)
        TC->>TS: create(request)
        TS->>VAL: validateNotPast(dueDate, null, LocalDate.now(clock))
        alt dueDate < today
            VAL-->>C: 400 Bad Request ("dueDate must not be in the past")
        else dueDate valid or null
            TS->>UL: findOrThrow(request.userId())
            UL->>UR: findById(userId)
            UR->>DB: SELECT * FROM users WHERE id = ?
            alt User missing
                DB-->>UL: empty
                UL-->>C: 404 Not Found ("User {id} not found")
            else User exists
                DB-->>UL: User entity
                TS->>TM: toEntity(request, owner)
                TM-->>TS: Task entity (defaults TODO / MEDIUM)
                TS->>TR: save(task)
                TR->>DB: INSERT INTO tasks (...) VALUES (...)
                DB-->>TR: Persisted Task with generated id
                TS->>TM: toResponse(saved, today)
                TM-->>TS: TaskResponse (computes overdue)
                TS-->>TC: TaskResponse
                TC-->>C: 201 Created + TaskResponse JSON
            end
        end
    end
```

### 4. Database Entity-Relationship Diagram

```mermaid
erDiagram
    users ||--o{ tasks : "owns (user_id)"
    users {
        BIGINT id PK "AUTO_INCREMENT"
        VARCHAR name "NOT NULL, max 100"
        VARCHAR email UK "NOT NULL, UNIQUE, max 254"
    }
    tasks {
        BIGINT id PK "AUTO_INCREMENT"
        VARCHAR title "NOT NULL, max 100"
        VARCHAR description "NULLABLE, max 500"
        ENUM status "TODO | IN_PROGRESS | DONE"
        BIGINT user_id FK "NOT NULL -> users.id"
        DATE due_date "NULLABLE"
        ENUM priority "LOW | MEDIUM | HIGH"
    }
```

### 5. CI/CD Pipeline Flow

```mermaid
flowchart LR
    DEV["Developer Push / PR"] --> PR{"Pull Request Workflows"}
    PR --> CC["commit-check.yml: Conventional commit regex"]
    PR --> PT["pr-title-check.yml: Conventional PR title"]
    PR --> VC["version-check.yml: pom.xml > origin/main"]
    PR --> COV["coverage.yml: mvn -B verify (100% JaCoCo) + artifact"]
    PR --> SQ["sonarqube.yml: mvn verify + SonarCloud Quality Gate"]

    MERGE["Merge / Push to main"] --> MAINCI["main CI: coverage.yml + sonarqube.yml"]
    MAINCI --> RENDER["Render Auto-Deploy (Dockerfile build)"]
    RENDER --> PROBE["GET /health == 200 UP"]
    PROBE --> LIVE["Live on onrender.com"]
```

### 6. Deployment Diagram

```mermaid
flowchart TB
    subgraph CLOUD["Production Cloud"]
        RWS["Render Web Service (Free Docker Plan, PORT env, non-root app user)"]
        ACM["Aiven Cloud MySQL 8.4 (defaultdb, port 18820, sslMode=REQUIRED)"]
        RWS -->|"JDBC over TLS"| ACM
    end

    subgraph LOCALCOMPOSE["Local Docker Compose Network"]
        API["api container (port 8080, SPRINGDOC_ENABLED=true)"]
        DB["db container (mysql:8.4, internal 3306 / host 3307, volume mysql_data)"]
        PS["prisma-studio container (node:22-bookworm-slim, port 5555)"]
        API -->|"jdbc:mysql://db:3306/taskdb"| DB
        PS -->|"mysql://db:3306/taskdb"| DB
    end
```

---

## Project Structure

```text
task-management-api/
├── .github/workflows/
│   ├── commit-check.yml                  # Validates conventional commit messages on PRs
│   ├── pr-title-check.yml                # Validates PR title follows type(scope): message
│   ├── version-check.yml                 # Enforces pom.xml version bump on PRs to main
│   ├── coverage.yml                      # Runs mvn -B verify, JaCoCo 100% gate, and uploads report artifact
│   └── sonarqube.yml                     # Runs Maven SonarCloud scan & waits for Quality Gate
├── docs/
│   ├── design-patterns.md                # Documents verified architectural & design patterns
│   └── solid-audit.md                    # Point-in-time SOLID principles audit report
├── postman/
│   └── Task-Management-API.postman_collection.json   # 140-request regression & edge-case collection
├── prisma/
│   └── schema.prisma                     # Mirrors Hibernate MySQL tables for Prisma Studio viewing
├── src/
│   ├── main/
│   │   ├── java/com/taskmanager/
│   │   │   ├── TaskManagerApplication.java           # Spring Boot entry point & @Bean Clock wiring
│   │   │   ├── config/WebCorsConfig.java             # Externalized CORS mapping for /api/**
│   │   │   ├── controller/                           # HealthController, UserController, TaskController
│   │   │   ├── dto/request/                          # Validated request records & sealed PatchRequest
│   │   │   ├── dto/response/                         # UserResponse, TaskResponse records
│   │   │   ├── exception/
│   │   │   │   ├── GlobalExceptionHandler.java       # Unified JSON error mapping (@RestControllerAdvice)
│   │   │   │   └── unchecked/                        # ApiException base & 400/404/409 subclasses
│   │   │   ├── mapper/                               # UserMapper, TaskMapper (DTO <-> Entity)
│   │   │   ├── model/                                # User, Task (@Entity), TaskStatus, TaskPriority, TaskSort, @EnumLabel
│   │   │   ├── repository/                           # UserRepository, TaskRepository (+ Custom/Impl), TaskOwnershipQuery, TaskSpecifications, Sort Strategies
│   │   │   └── service/                              # UserService, TaskService, UserLookup, TaskDueDateValidator, DatabaseHealthService
│   │   └── resources/
│   │       ├── application.properties                # Base config (local MySQL defaults, HikariCP, logging)
│   │       ├── application-prod.properties           # Production profile (0.0.0.0:$PORT, stdout, error hiding, Swagger toggle)
│   │       └── static/index.html                     # Built-in Web Frontend UI served at GET /
│   └── test/
│       ├── java/com/taskmanager/
│       │   ├── config/                               # WebCorsConfigTest (unit)
│       │   ├── controller/                           # @WebMvcTest controller slices (Health, User, Task)
│       │   ├── dto/request/                          # PatchRequestTest (unit)
│       │   ├── exception/                            # GlobalExceptionHandlerTest (unit)
│       │   ├── integration/                          # TaskManagementIntegrationTest (@SpringBootTest end-to-end)
│       │   ├── mapper/                               # TaskMapperTest, UserMapperTest (unit)
│       │   ├── model/                                # TaskTest, TaskSortTest (unit)
│       │   ├── repository/                           # @DataJpaTest slices + TaskRepositoryImplTest
│       │   ├── service/                              # Service, Lookup, DueDateValidator, DatabaseHealth unit tests
│       │   └── testsupport/TestFixtures.java         # Shared test builders, JSON helpers, and FIXED_CLOCK
│       └── resources/application-test.properties     # H2 in-memory MySQL-mode configuration
├── .dockerignore                             # Excludes local files, docs, secrets, and Compose files from API image
├── .env.example                              # Template of environment variables (copy to .env locally)
├── .gitignore                                # Ignores target/, .env, logs/, IDE folders, node_modules/
├── Dockerfile                                # Multi-stage Java 21 Maven build + Alpine JRE runtime
├── Dockerfile.studio                         # Node 22 Bookworm image running Prisma Studio on port 5555
├── Dockerfile.studio.dockerignore            # Keeps Prisma Studio Docker build context strictly to prisma/schema.prisma
├── docker-compose.yml                        # Single-command local stack: db (mysql:8.4) + api + prisma-studio
├── MASTER_GUIDE.md                           # Early milestone learning & architecture reference guide
├── mvnw / mvnw.cmd / .mvn/                   # Maven Wrapper scripts & configuration (Maven 3.9.12)
├── pom.xml                                   # Maven project definition, Java 21, Spring Boot 4.1.2, JaCoCo 100% gate
└── render.yaml                               # Render Infrastructure Blueprint (Docker Web Service + /health check)
```

---

## API Documentation

Base URLs:
- **Local / Docker Compose:** `http://localhost:8080`
- **Production (Render):** `https://task-management-api-bza7.onrender.com`
- **Built-in Web Frontend:** `GET /` serves [index.html](src/main/resources/static/index.html) directly.

### Complete Endpoint Reference

| Method | URL | Description | Request Body / Query Params | Success Response | Possible Status Codes |
|---|---|---|---|---|---|
| `GET` | `/health` | Check app & DB connectivity | None | `{"status":"UP","database":"UP"}` | `200`, `503` |
| `GET` | `/api/users` | List all users | None | `List<UserResponse>` | `200`, `503` |
| `GET` | `/api/users/{id}` | Get user by ID | Path `id` (`Long`) | `UserResponse` | `200`, `400`, `404`, `503` |
| `POST` | `/api/users` | Create a new user | `CreateUserRequest` (`name`, `email`) | `UserResponse` | `201`, `400`, `409`, `415`, `503` |
| `PUT` | `/api/users/{id}` | Replace all fields of a user | Path `id`, `UpdateUserRequest` (`name`, `email`) | `UserResponse` | `200`, `400`, `404`, `409`, `415`, `503` |
| `PATCH` | `/api/users/{id}` | Partially update a user | Path `id`, `PatchUserRequest` (`name?`, `email?`) | `UserResponse` | `200`, `400`, `404`, `409`, `415`, `503` |
| `DELETE` | `/api/users/{id}` | Delete a user (if no tasks) | Path `id` (`Long`) | Empty body | `204`, `400`, `404`, `409`, `503` |
| `GET` | `/api/tasks` | Search, filter & sort tasks | Query: `status?`, `userId?`, `priority?`, `overdue?`, `sort?` | `List<TaskResponse>` | `200`, `400`, `503` |
| `GET` | `/api/tasks/{id}` | Get task by ID | Path `id` (`Long`) | `TaskResponse` | `200`, `400`, `404`, `503` |
| `POST` | `/api/tasks` | Create a new task | `CreateTaskRequest` | `TaskResponse` | `201`, `400`, `404`, `415`, `503` |
| `PUT` | `/api/tasks/{id}` | Replace all fields of a task | Path `id`, `UpdateTaskRequest` | `TaskResponse` | `200`, `400`, `404`, `415`, `503` |
| `PATCH` | `/api/tasks/{id}` | Partially update a task | Path `id`, `PatchTaskRequest` | `TaskResponse` | `200`, `400`, `404`, `415`, `503` |
| `DELETE` | `/api/tasks/{id}` | Delete a task | Path `id` (`Long`) | Empty body | `204`, `400`, `404`, `503` |

*(Unknown endpoints return `404` and unsupported HTTP methods such as `PATCH /api/users` return `405`.)*

### Example Requests and Responses

#### `GET /health`
Response (`200 OK`):
```json
{
  "status": "UP",
  "database": "UP"
}
```
Response (`503 Service Unavailable`):
```json
{
  "status": "DOWN",
  "database": "DOWN"
}
```

#### `POST /api/users`
Request:
```json
{
  "name": "  Mayur K  ",
  "email": "mayur@example.com"
}
```
Response (`201 Created`):
```json
{
  "id": 1,
  "name": "Mayur K",
  "email": "mayur@example.com"
}
```

#### `GET /api/users` and `GET /api/users/{id}`
`GET /api/users` Response (`200 OK`):
```json
[
  {
    "id": 1,
    "name": "Mayur K",
    "email": "mayur@example.com"
  }
]
```
`GET /api/users/1` Response (`200 OK`):
```json
{
  "id": 1,
  "name": "Mayur K",
  "email": "mayur@example.com"
}
```

#### `PUT /api/users/{id}` and `PATCH /api/users/{id}`
`PUT /api/users/1` Request (all fields required):
```json
{
  "name": "Mayur Updated",
  "email": "mayur.updated@example.com"
}
```
`PATCH /api/users/1` Request (at least one non-null field):
```json
{
  "name": "Mayur Patched"
}
```
Response (`200 OK`):
```json
{
  "id": 1,
  "name": "Mayur Patched",
  "email": "mayur.updated@example.com"
}
```

#### `DELETE /api/users/{id}` and `DELETE /api/tasks/{id}`
Response (`204 No Content`): empty response body. *(Deleting a user with tasks returns `409 Conflict`.)*

#### `POST /api/tasks`
Request (`status` defaults to `TODO`, `priority` defaults to `MEDIUM`, `description` and `dueDate` optional):
```json
{
  "title": "Deploy API to Render",
  "description": "Verify /health endpoint after deployment",
  "status": "TODO",
  "userId": 1,
  "dueDate": "2026-12-20",
  "priority": "HIGH"
}
```
Response (`201 Created`):
```json
{
  "id": 1,
  "title": "Deploy API to Render",
  "description": "Verify /health endpoint after deployment",
  "status": "TODO",
  "userId": 1,
  "dueDate": "2026-12-20",
  "priority": "HIGH",
  "overdue": false
}
```

#### `GET /api/tasks` and `GET /api/tasks/{id}`
Example queries:
- `GET /api/tasks`
- `GET /api/tasks?status=TODO&userId=1&priority=HIGH&overdue=false&sort=priority`
- `GET /api/tasks?sort=dueDate`

`GET /api/tasks` Response (`200 OK`):
```json
[
  {
    "id": 1,
    "title": "Deploy API to Render",
    "description": "Verify /health endpoint after deployment",
    "status": "TODO",
    "userId": 1,
    "dueDate": "2026-12-20",
    "priority": "HIGH",
    "overdue": false
  }
]
```

#### `PUT /api/tasks/{id}` and `PATCH /api/tasks/{id}`
`PUT /api/tasks/1` Request (`title`, `status`, `userId` required; omit or set `null` on `description`/`dueDate` to clear them; omitted `priority` defaults to `MEDIUM`):
```json
{
  "title": "Deploy API to Render",
  "description": null,
  "status": "IN_PROGRESS",
  "userId": 1,
  "dueDate": "2026-12-24",
  "priority": "HIGH"
}
```
`PATCH /api/tasks/1` Request (only non-null fields change; `{}` returns `400 Bad Request`):
```json
{
  "status": "DONE"
}
```
Response (`200 OK`):
```json
{
  "id": 1,
  "title": "Deploy API to Render",
  "description": null,
  "status": "DONE",
  "userId": 1,
  "dueDate": "2026-12-24",
  "priority": "HIGH",
  "overdue": false
}
```

### Swagger / OpenAPI and Postman Collection

- **Swagger UI:** `/swagger-ui.html` (e.g. `http://localhost:8080/swagger-ui.html`)
- **OpenAPI 3.1 JSON / YAML:** `/v3/api-docs` and `/v3/api-docs.yaml`
- **Production toggle:** Enabled locally (`default` Spring profile) and in `docker-compose.yml` (`SPRINGDOC_ENABLED=true`). Disabled by default when `SPRING_PROFILES_ACTIVE=prod` ([application-prod.properties](src/main/resources/application-prod.properties#L28-L29)); set `SPRINGDOC_ENABLED=true` in Render/Docker env vars to expose Swagger UI in `prod`.
- **Postman Collection:** [postman/Task-Management-API.postman_collection.json](postman/Task-Management-API.postman_collection.json) contains **140 requests** across 4 ordered folders:
  1. `1. Users - Main & Edge Cases` (`16` requests)
  2. `2. Tasks - Main & Edge Cases` (`40` requests)
  3. `3. Error & Validation Cases` (`65` requests)
  4. `4. Cleanup & Verification` (`19` requests)
  - **How to use:** In Postman, click **Import** -> select [Task-Management-API.postman_collection.json](postman/Task-Management-API.postman_collection.json) -> set collection variable `baseUrl` (`http://localhost:8080` or `https://task-management-api-bza7.onrender.com`) -> run the whole collection in order via **Collection Runner**, or run headless with Newman:
    ```bash
    npx --yes newman run postman/Task-Management-API.postman_collection.json \
      --env-var "baseUrl=http://localhost:8080" \
      --delay-request 100
    ```

### Standard Error Response Format

**Bean Validation Errors (`400 Bad Request`):**
```json
{
  "status": 400,
  "message": "Validation failed",
  "errors": {
    "title": "title is required",
    "userId": "userId is required"
  }
}
```

**Domain, Format, Constraint, Method, Route, and Outage Errors (`400` / `404` / `405` / `409` / `415` / `503` / `500`):**
```json
{
  "status": 409,
  "message": "User 1 still has tasks; delete them first"
}
```

---

## Database

### Why MySQL and Schema Design

MySQL 8.x/8.4 provides ACID transactions, strict `FOREIGN KEY` constraints (`tasks.user_id -> users.id`), `UNIQUE` email constraints, and standard case-insensitive collations (`utf8mb4_unicode_ci` by default on MySQL) that match the project's domain requirements (`User` owns zero or many `Task` rows).

- **`users` table:** `id` (`BIGINT AUTO_INCREMENT PK`), `name` (`VARCHAR(100) NOT NULL`), `email` (`VARCHAR(254) NOT NULL UNIQUE`).
- **`tasks` table:** `id` (`BIGINT AUTO_INCREMENT PK`), `title` (`VARCHAR(100) NOT NULL`), `description` (`VARCHAR(500) NULL`), `status` (`ENUM('DONE','IN_PROGRESS','TODO') NOT NULL`), `user_id` (`BIGINT NOT NULL FK -> users.id`), `due_date` (`DATE NULL`), `priority` (`ENUM('HIGH','LOW','MEDIUM') NOT NULL`).
- `Task.user` uses `@ManyToOne(fetch = FetchType.LAZY, optional = false)` (`Task.java:35-37`).
- `overdue` is computed dynamically (`dueDate != null && dueDate.isBefore(today) && status != DONE`) and is **not** stored as a database column.

### Local vs. Cloud vs. Test Connection Configuration

- **Local Maven ([application.properties](src/main/resources/application.properties#L11-L19)):**
  - `spring.datasource.url=${DB_URL:jdbc:mysql://localhost:3306/${DB_NAME:taskdb}}`
  - `spring.datasource.username=${DB_USERNAME:taskuser}`
  - `spring.datasource.password=${DB_PASSWORD}` *(required; no default)*
  - HikariCP `maximum-pool-size=${DB_POOL_SIZE:10}`, `open-in-view=false`, `ddl-auto=${JPA_DDL_AUTO:update}`, `show-sql=true`.
- **Cloud / Production ([application-prod.properties](src/main/resources/application-prod.properties#L15-L26)):**
  - Set `DB_URL` explicitly with TLS: e.g. `jdbc:mysql://<host>:18820/defaultdb?sslMode=REQUIRED&serverTimezone=UTC`.
  - Tunes HikariCP for smaller free-tier DBs (`maximum-pool-size=5`, `minimum-idle=1`, `keepalive-time=60000`, `connection-timeout=20000`, `initialization-fail-timeout=15000`), sets `show-sql=false`, and logs to stdout.
- **Docker Compose (`docker-compose.yml`):**
  - Uses `jdbc:mysql://db:3306/taskdb?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC` over Compose's private bridge network, mapped to host port `3307` (`DB_HOST_PORT:-3307`).
- **Tests ([application-test.properties](src/test/resources/application-test.properties)):**
  - Runs in-memory H2 in MySQL compatibility mode (`jdbc:h2:mem:taskdb;MODE=MySQL;DB_CLOSE_DELAY=-1`, `ddl-auto=create-drop`).

### Database Viewer (Prisma Studio + MySQL Client Options)

Although this backend is Spring Boot/Hibernate (not Node.js), the repository explicitly includes **Prisma Studio** purely as a visual read/browse UI:

- [prisma/schema.prisma](prisma/schema.prisma) mirrors the Hibernate-managed `users` and `tasks` tables and reads `PRISMA_DATABASE_URL` *(Hibernate still owns table creation/updates)*.
- **Via Docker Compose (automatic):** Starts `prisma-studio` ([Dockerfile.studio](Dockerfile.studio)) at `http://localhost:5555` once `api` is healthy.
- **Via CLI against local or Aiven MySQL:** Set `PRISMA_DATABASE_URL` in `.env` (`sslaccept=accept_invalid_certs` for Aiven TLS) and run:
  ```bash
  npx --yes prisma@6 studio
  ```
- **Alternative SQL Clients:** You can also inspect the MySQL database via **MySQL Workbench** (host `127.0.0.1`, port `3306` local or `3307` Docker Compose, schema `taskdb`) or Docker CLI:
  ```bash
  docker compose exec db mysql --default-character-set=utf8mb4 -utaskuser -ptaskpass taskdb -e "SHOW TABLES; SELECT * FROM users; SELECT * FROM tasks;"
  ```

---

## Design Principles and Patterns

### SOLID Compliance Analysis

| Principle | Status | Real Evidence in This Codebase |
|---|---|---|
| **S — Single Responsibility** | Strong | Controllers ([UserController.java](src/main/java/com/taskmanager/controller/UserController.java), [TaskController.java](src/main/java/com/taskmanager/controller/TaskController.java), [HealthController.java](src/main/java/com/taskmanager/controller/HealthController.java)) only handle HTTP routing; domain checks live in [Task.java](src/main/java/com/taskmanager/model/Task.java), [TaskDueDateValidator.java](src/main/java/com/taskmanager/service/TaskDueDateValidator.java), and [UserLookup.java](src/main/java/com/taskmanager/service/UserLookup.java); entity-DTO conversion lives in [UserMapper.java](src/main/java/com/taskmanager/mapper/UserMapper.java) and [TaskMapper.java](src/main/java/com/taskmanager/mapper/TaskMapper.java). |
| **O — Open/Closed** | Strong | New sort modes only need a `TaskSort` value + a `TaskSortStrategy` `@Component` bean ([PriorityTaskSortStrategy.java](src/main/java/com/taskmanager/repository/PriorityTaskSortStrategy.java), [DueDateTaskSortStrategy.java](src/main/java/com/taskmanager/repository/DueDateTaskSortStrategy.java)); [GlobalExceptionHandler.java](src/main/java/com/taskmanager/exception/GlobalExceptionHandler.java) handles any `ApiException` subclass, `@EnumLabel` enum, and `SCALAR_FORMAT_HINTS` entry without modifying core handlers. |
| **L — Liskov Substitution** | Strong | [PatchRequest.java](src/main/java/com/taskmanager/dto/request/PatchRequest.java) is a `sealed interface permits PatchTaskRequest, PatchUserRequest`, guaranteeing only Java records use reflective `getRecordComponents()` safely; all `ApiException` subclasses honor `getStatus()` and `getMessage()`. |
| **I — Interface Segregation** | Strong | Request DTOs are split by HTTP verb (`Create*`, `Update*`, `Patch*`); [UserService.java](src/main/java/com/taskmanager/service/UserService.java) depends only on narrow [TaskOwnershipQuery.java](src/main/java/com/taskmanager/repository/TaskOwnershipQuery.java) (`existsByUserId`) rather than all of `TaskRepository`; `TaskRepository` omits unused `JpaSpecificationExecutor`. |
| **D — Dependency Inversion** | Strong | Every bean uses constructor injection (zero field/setter `@Autowired`), services depend on repository interfaces ([UserRepository.java](src/main/java/com/taskmanager/repository/UserRepository.java), [TaskRepository.java](src/main/java/com/taskmanager/repository/TaskRepository.java)), and time depends on an injectable `java.time.Clock` bean ([TaskManagerApplication.java](src/main/java/com/taskmanager/TaskManagerApplication.java#L14-L17)). |

### Implemented Design Patterns

- **Layered Architecture:** `Controller -> Service -> Mapper -> Repository -> MySQL` ([TaskController.java](src/main/java/com/taskmanager/controller/TaskController.java), [TaskService.java](src/main/java/com/taskmanager/service/TaskService.java), [TaskMapper.java](src/main/java/com/taskmanager/mapper/TaskMapper.java), [TaskRepository.java](src/main/java/com/taskmanager/repository/TaskRepository.java)).
- **Repository & Custom Fragment Pattern:** [TaskRepository.java](src/main/java/com/taskmanager/repository/TaskRepository.java) combines `JpaRepository`, [TaskRepositoryCustom.java](src/main/java/com/taskmanager/repository/TaskRepositoryCustom.java) ([TaskRepositoryImpl.java](src/main/java/com/taskmanager/repository/TaskRepositoryImpl.java)), and [TaskOwnershipQuery.java](src/main/java/com/taskmanager/repository/TaskOwnershipQuery.java).
- **Specification Pattern:** [TaskSpecifications.java](src/main/java/com/taskmanager/repository/TaskSpecifications.java) composes dynamic non-null JPA Criteria `Predicate`s (`withFilters`).
- **Strategy Pattern:** [TaskSortStrategy.java](src/main/java/com/taskmanager/repository/TaskSortStrategy.java) with [PriorityTaskSortStrategy.java](src/main/java/com/taskmanager/repository/PriorityTaskSortStrategy.java) and [DueDateTaskSortStrategy.java](src/main/java/com/taskmanager/repository/DueDateTaskSortStrategy.java), validated for completeness via `EnumSet.allOf(TaskSort.class)` at startup in [TaskRepositoryImpl.java](src/main/java/com/taskmanager/repository/TaskRepositoryImpl.java#L39-L41).
- **DTO + Mapper Pattern:** Request/response Java records keep JPA `@Entity` classes out of API payloads ([UserResponse.java](src/main/java/com/taskmanager/dto/response/UserResponse.java), [TaskResponse.java](src/main/java/com/taskmanager/dto/response/TaskResponse.java)).
- **Dependency Injection & Spring Singleton Beans:** Constructor-injected Spring `@Service`, `@Repository`, `@Component`, `@Configuration`, and `@Bean` singletons across the application.
- **Centralized Global Exception Handling:** [GlobalExceptionHandler.java](src/main/java/com/taskmanager/exception/GlobalExceptionHandler.java) (`@RestControllerAdvice`) + [ApiException.java](src/main/java/com/taskmanager/exception/unchecked/ApiException.java) hierarchy.
- **Builder / Factory / State / Observer Patterns:** *Not implemented* (documented in [design-patterns.md](docs/design-patterns.md#L88-L93) as unnecessary for DTO records and free status transitions).

### Honest Weaknesses & Areas for Improvement

1. **Duplicated `overdue` rule:** Both `Task.isOverdue(LocalDate)` ([Task.java](src/main/java/com/taskmanager/model/Task.java#L122-L124)) and `TaskSpecifications.overduePredicate(...)` ([TaskSpecifications.java](src/main/java/com/taskmanager/repository/TaskSpecifications.java#L61-L73)) express the overdue condition so SQL filtering and Java response mapping stay decoupled; parity is verified across all 12 `(dueDate, status)` combinations in [TaskRepositoryDataJpaTest.java](src/test/java/com/taskmanager/repository/TaskRepositoryDataJpaTest.java).
2. **H2 test parity vs. MySQL:** H2's `MODE=MySQL` schema defaults to case-sensitive `UNIQUE` string comparison unless explicitly configured, whereas MySQL defaults to case-insensitive collation.
3. **Production DDL management:** `ddl-auto=update` is convenient now, but real schema changes (column renames/drops) require Flyway/Liquibase migrations + `ddl-auto=validate`.
4. **Jackson exception coupling:** [GlobalExceptionHandler.java](src/main/java/com/taskmanager/exception/GlobalExceptionHandler.java#L24) inspects `tools.jackson.databind.exc.InvalidFormatException` directly to produce helpful enum/date error messages.

---

## Testing and Code Coverage

### Test Layers

| Layer / Tag | Scope | Count (Methods / Executions) | Classes |
|---|---|---:|---|
| `@Tag("unit")` | Services, Mappers, Models, PatchRequest, CORS config, Exception Handler, Repo startup guard | `74` methods (`98` executions) | 13 classes (Mockito 5 / plain JUnit 6, fixed `Clock`) |
| `@Tag("slice")` | HTTP validation/routing (`@WebMvcTest`) and JPA Criteria/SQL (`@DataJpaTest` on H2) | `39` methods (`40` executions) | 5 classes (3 WebMvc + 2 DataJpa) |
| `@Tag("integration")` | Full-stack Spring context + MockMvc + Hibernate + H2 (`@SpringBootTest`) | `8` methods (`10` executions) | 1 class ([TaskManagementIntegrationTest.java](src/test/java/com/taskmanager/integration/TaskManagementIntegrationTest.java)) |
| **Total** | **Full Test Pyramid** | **`121` methods (`148` executions)** | **19 test classes** |

#### Test Breakdown by File

| Test Class | Tag | Methods (Executions) | Coverage Focus |
|---|---|---:|---|
| `UserServiceTest` | `unit` | 17 (17) | User CRUD, `PATCH`, case-insensitive email conflict, delete conflict |
| `TaskServiceTest` | `unit` | 20 (24) | Task search/sort validation, CRUD, `Clock`-based due dates |
| `UserLookupTest` | `unit` | 2 (2) | Shared user lookup and `404` error |
| `TaskDueDateValidatorTest` | `unit` | 2 (5) | Parameterized due-date rules (null, today, future, kept past vs new past) |
| `DatabaseHealthServiceTest` | `unit` | 3 (3) | JDBC `Connection.isValid(2)` (`true`, `false`, `SQLException`) |
| `WebCorsConfigTest` | `unit` | 2 (2) | Origin trimming and empty-list CORS skip |
| `PatchRequestTest` | `unit` | 3 (3) | Reflection field detection, empty-body `400`, accessor failure handling |
| `TaskTest` | `unit` | 2 (5) | Parameterized `isOverdue(today)` boundaries & `effectivePriority()` |
| `TaskSortTest` | `unit` | 3 (5) | Parameterized `fromQueryParam` parsing and invalid sort rejection |
| `TaskMapperTest` | `unit` | 7 (7) | Entity/DTO mapping, `TODO`/`MEDIUM` defaults, `PUT`/`PATCH` |
| `UserMapperTest` | `unit` | 4 (5) | Whitespace trimming on create/update/parameterized `PATCH`, DTO mapping |
| `TaskRepositoryImplTest` | `unit` | 1 (1) | Startup guard failing if a `TaskSortStrategy` is missing |
| `GlobalExceptionHandlerTest` | `unit` | 8 (19) | All `@ExceptionHandler` methods (`400`/`404`/`405`/`409`/`500`/`503`) |
| `HealthControllerWebMvcTest` | `slice` | 2 (2) | `/health` HTTP `200 UP` vs `503 DOWN` |
| `UserControllerWebMvcTest` | `slice` | 14 (14) | `/api/users` endpoints, `@Valid`, malformed JSON, `405`, `409`, `415` |
| `TaskControllerWebMvcTest` | `slice` | 14 (15) | `/api/tasks` endpoints, query binding, `InvalidFormatException`, CORS |
| `UserRepositoryDataJpaTest` | `slice` | 2 (2) | Generated IDs, `findByEmailIgnoreCase`, `UNIQUE` email constraint |
| `TaskRepositoryDataJpaTest` | `slice` | 7 (7) | `existsByUserId`, FK integrity, filters, DB sorting, 1-query `JOIN FETCH`, overdue matrix |
| `TaskManagementIntegrationTest` | `integration` | 8 (10) | Full HTTP+H2 flows, double delete `404`, `POST`/`PUT`/`PATCH` duplicate email `409`, `/` UI |

### How to Run Tests

```bash
# Run full clean build, all 148 test executions, JAR packaging, and 100% JaCoCo check
./mvnw clean verify

# Run only tests (without package/verify check)
./mvnw test

# Filter by JUnit @Tag
./mvnw test -Dgroups=unit
./mvnw test -Dgroups=slice
./mvnw test -Dgroups=integration

# Run one test class
./mvnw test -Dtest=TaskServiceTest
```

### JaCoCo Coverage Configuration & Real Results

- **Configuration ([pom.xml](pom.xml#L84-L137)):** `jacoco-maven-plugin` `0.8.16` prepares the agent before tests, writes the HTML report to `target/site/jacoco/index.html` (and XML to `target/site/jacoco/jacoco.xml`), and fails `mvn verify` if `BUNDLE` `LINE` or `BRANCH` coverage is below **`1.00` (`100%`)**.
- **Exclusion:** `com/taskmanager/TaskManagerApplication.class` (Spring Boot `main()` entry point and pure `@Bean Clock` wiring).

Measured from `./mvnw clean verify` (`35` analyzed classes, `0` missed items anywhere):

| Package | Line Coverage | Branch Coverage | Method Coverage | Instruction Coverage |
|---|---:|---:|---:|---:|
| `com.taskmanager.config` | `14/14` (`100.0%`) | `4/4` (`100.0%`) | `4/4` (`100.0%`) | `81/81` (`100.0%`) |
| `com.taskmanager.controller` | `27/27` (`100.0%`) | `2/2` (`100.0%`) | `16/16` (`100.0%`) | `105/105` (`100.0%`) |
| `com.taskmanager.dto.request` | `18/18` (`100.0%`) | `6/6` (`100.0%`) | `8/8` (`100.0%`) | `149/149` (`100.0%`) |
| `com.taskmanager.dto.response` | `2/2` (`100.0%`) | `0/0` (`100.0%`) | `2/2` (`100.0%`) | `39/39` (`100.0%`) |
| `com.taskmanager.exception` | `47/47` (`100.0%`) | `18/18` (`100.0%`) | `15/15` (`100.0%`) | `218/218` (`100.0%`) |
| `com.taskmanager.exception.unchecked` | `12/12` (`100.0%`) | `0/0` (`100.0%`) | `6/6` (`100.0%`) | `34/34` (`100.0%`) |
| `com.taskmanager.mapper` | `49/49` (`100.0%`) | `8/8` (`100.0%`) | `15/15` (`100.0%`) | `198/198` (`100.0%`) |
| `com.taskmanager.model` | `72/72` (`100.0%`) | `18/18` (`100.0%`) | `34/34` (`100.0%`) | `259/259` (`100.0%`) |
| `com.taskmanager.repository` | `60/60` (`100.0%`) | `12/12` (`100.0%`) | `20/20` (`100.0%`) | `366/366` (`100.0%`) |
| `com.taskmanager.service` | `92/92` (`100.0%`) | `14/14` (`100.0%`) | `29/29` (`100.0%`) | `443/443` (`100.0%`) |
| **Total (`35` classes)** | **`393/393` (`100.0%`)** | **`82/82` (`100.0%`)** | **`149/149` (`100.0%`)** | **`1892/1892` (`100.0%`)** |

*(Open the visual report locally on macOS via `open target/site/jacoco/index.html`.)*

---

## Docker

### Line-by-Line Walkthrough of `Dockerfile`

| Line(s) | Instruction | Purpose |
|---|---|---|
| `1` | `# syntax=docker/dockerfile:1` | Enables BuildKit Dockerfile frontend features |
| `4-6` | `FROM maven:3.9.9-eclipse-temurin-21 AS build` / `WORKDIR /app` | Starts Stage 1 builder with JDK 21 + Maven |
| `8-10` | `COPY mvnw pom.xml ./` / `COPY .mvn .mvn` / `./mvnw -B dependency:go-offline` | Copies build descriptors first so Docker caches Maven dependencies across code-only edits |
| `12-13` | `COPY src src` / `RUN ./mvnw -B clean verify && cp target/task-management-api-*.jar /app/app.jar` | Compiles, runs all tests + 100% JaCoCo gate, and produces executable fat JAR |
| `16-18` | `FROM eclipse-temurin:21-jre-alpine AS runtime` / `WORKDIR /app` | Starts Stage 2 slim runtime without Maven, JDK compiler tools, or `target/` artifacts |
| `20-25` | `addgroup -S app && adduser -S app -G app` / `COPY --from=build` / `chown` / `USER app` | Runs JVM as an unprivileged non-root Linux user for container security |
| `27-28` | `ENV SPRING_PROFILES_ACTIVE=prod` / `JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0"` | Activates `prod` settings and limits JVM heap to 75% of container RAM |
| `30-33` | `EXPOSE 8080` / `HEALTHCHECK ... wget ... http://127.0.0.1:${PORT:-8080}/health` | Documents container port and probes `/health` every 30s (`40s` start grace) |
| `35` | `ENTRYPOINT ["java", "-jar", "app.jar"]` | Starts the Spring Boot application |

### Docker Images & Why Each Tag Was Chosen

| Service / Stage | Exact Image Tag | Why Chosen |
|---|---|---|
| API Builder ([Dockerfile](Dockerfile#L4)) | `maven:3.9.9-eclipse-temurin-21` | Full JDK 21 + Maven toolchain (`linux/amd64` for Render and `linux/arm64` for Apple Silicon) to compile and test |
| API Runtime ([Dockerfile](Dockerfile#L16)) | `eclipse-temurin:21-jre-alpine` | JRE-only (no `javac`/Maven) on Alpine Linux for a small attack surface and minimal image footprint |
| Local MySQL ([docker-compose.yml](docker-compose.yml#L3)) | `mysql:8.4` | LTS MySQL 8.4 matching the Aiven Cloud MySQL 8.4 engine version |
| Prisma Studio ([Dockerfile.studio](Dockerfile.studio#L1)) | `node:22-bookworm-slim` | Debian Bookworm (`glibc` + `openssl`) ensures Prisma Studio's query engine runs reliably without Alpine `musl` library issues, while [Dockerfile.studio.dockerignore](Dockerfile.studio.dockerignore) keeps build context to only [prisma/schema.prisma](prisma/schema.prisma) |

### Docker Compose Architecture ([docker-compose.yml](docker-compose.yml))

| Service | Container Role | Port Mapping | Volumes / Dependencies | Health Check |
|---|---|---|---|---|
| `db` | `mysql:8.4` (`taskdb`) | `${DB_HOST_PORT:-3307}:3306` | Persistent named volume `mysql_data` (`/var/lib/mysql`) | `mysqladmin ping -h 127.0.0.1 -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" --silent` (every 5s) |
| `api` | Built from `Dockerfile` (`prod` + `SPRINGDOC_ENABLED=true`) | `${PORT:-8080}:${PORT:-8080}` | `depends_on: db (service_healthy)`, bridge network `default` | `wget -qO- http://127.0.0.1:${PORT:-8080}/health` (every 5s) |
| `prisma-studio` | Built from `Dockerfile.studio` | `${PRISMA_STUDIO_PORT:-5555}:5555` | `depends_on: api (service_healthy)` so Hibernate tables exist before Studio starts | `wget -qO- http://127.0.0.1:5555/` (every 5s) |

- [.dockerignore](.dockerignore) excludes `.git`, `.github`, `.idea`, `.vscode`, `.DS_Store`, `target`, `logs`, `.env`, `.env.example`, `docs`, `postman`, `prisma`, `node_modules`, `*.md`, `Dockerfile`, `render.yaml`, `docker-compose.yml`, and Studio Docker files from the API image build context.

### Docker Commands

```bash
# Single-command full stack (MySQL + API + Web UI + Swagger + Prisma Studio)
docker compose up --build

# Stop containers (preserve MySQL data) or reset everything including volumes
docker compose down
docker compose down -v

# Build and run only the API container
docker build -t task-management-api:local .
docker run --rm -p 8080:8080 \
  -e DB_URL="jdbc:mysql://host.docker.internal:3306/taskdb?allowPublicKeyRetrieval=true&useSSL=false" \
  -e DB_NAME=taskdb \
  -e DB_USERNAME=taskuser \
  -e DB_PASSWORD="your_password" \
  task-management-api:local
```

---

## How to Run the Project

### Prerequisites

- **JDK `21`** (or newer, compiled with `--release 21`)
- **Maven** (`3.9+`, or use included `./mvnw`)
- **MySQL `8.x` / `8.4`** (only needed when running locally without Docker Compose)
- **Docker Desktop** (for container / Compose workflows)

### Option 1: Run Locally with Maven and Local MySQL

1. Start local MySQL (macOS Homebrew example):
   ```bash
   brew install mysql
   brew services start mysql
   ```
2. Create the database and dedicated user:
   ```sql
   CREATE DATABASE IF NOT EXISTS taskdb
     CHARACTER SET utf8mb4
     COLLATE utf8mb4_unicode_ci;

   CREATE USER IF NOT EXISTS 'taskuser'@'localhost' IDENTIFIED BY 'your_strong_password';
   GRANT ALL PRIVILEGES ON taskdb.* TO 'taskuser'@'localhost';
   FLUSH PRIVILEGES;
   ```
3. Configure `.env` (git-ignored) and export variables:
   ```bash
   cp .env.example .env
   # Edit .env and set your real DB_PASSWORD
   set -a
   source .env
   set +a
   ```
4. Start the API:
   ```bash
   ./mvnw spring-boot:run
   ```

### Option 2: Run with Docker Only (Against Existing Local/Cloud MySQL)

```bash
docker build -t task-management-api:local .
docker run --rm -p 10000:10000 \
  -e PORT=10000 \
  -e DB_URL="jdbc:mysql://host.docker.internal:3306/taskdb?allowPublicKeyRetrieval=true&useSSL=false" \
  -e DB_NAME=taskdb \
  -e DB_USERNAME=taskuser \
  -e DB_PASSWORD="your_strong_password" \
  -e CORS_ALLOWED_ORIGINS="http://localhost:3000,http://localhost:8080" \
  -e SPRINGDOC_ENABLED=true \
  task-management-api:local
```

### Option 3: Run Everything with Docker Compose (Recommended)

Starts `db` (MySQL 8.4), `api`, and `prisma-studio` with isolated defaults (`taskdb` / `taskuser` / `taskpass`) that do not collide with local port `3306` or `.env`:

```bash
docker compose up --build
```

If port `8080` or `5555` is already occupied on your machine, override ports inline:

```bash
PORT=18080 PRISMA_STUDIO_PORT=15555 DB_HOST_PORT=13307 docker compose up --build
```

### Environment Variables Reference

| Variable | Purpose | Example | Required / Default |
|---|---|---|---|
| `DB_URL` | Full JDBC URL for production/cloud MySQL | `jdbc:mysql://host:18820/defaultdb?sslMode=REQUIRED&serverTimezone=UTC` | Optional (`jdbc:mysql://localhost:3306/${DB_NAME:taskdb}`) |
| `DB_NAME` | Schema name when `DB_URL` is omitted | `taskdb` | Optional (default `taskdb`) |
| `DB_USERNAME` | Database login username | `taskuser` / `avnadmin` | Optional locally (`taskuser`); required for Aiven (`sync: false`) |
| `DB_PASSWORD` | Database login password | `secret_password` | **Required** in Spring app (`application.properties`, no default) |
| `PORT` | HTTP port bound by Tomcat (`server.address=0.0.0.0`) | `10000` | Optional (default `8080`; injected by Render) |
| `SERVER_PORT` | Fallback local port if `PORT` is unset (`default` profile) | `9090` | Optional (default `8080`) |
| `SPRING_PROFILES_ACTIVE` | Selects `application-prod.properties` (`prod`) or `default` | `prod` | Optional (`default` locally; `prod` in Docker/Render) |
| `SPRING_APPLICATION_NAME` | Application name in logs | `task-management-api` | Optional (default `task-management-api`) |
| `DB_POOL_SIZE` | HikariCP `maximum-pool-size` | `5` | Optional (`10` default / `5` prod) |
| `JPA_DDL_AUTO` | Hibernate schema management (`update`, `validate`, `none`) | `validate` | Optional (default `update`) |
| `JPA_SHOW_SQL` | Prints SQL statements (`default` profile) | `false` | Optional (`true` local / `false` prod) |
| `APP_LOG_LEVEL` | Log level for `com.taskmanager` | `INFO` | Optional (`DEBUG` local / `INFO` prod) |
| `LOG_FILE` | Log file path (`default` profile; cleared in `prod`) | `logs/app.log` | Optional (`logs/app.log` local / stdout in `prod`) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated origins allowed for `/api/**` | `http://localhost:3000,http://localhost:8080` | Optional (default `http://localhost:3000,http://localhost:8080`) |
| `SPRINGDOC_ENABLED` | Enables `/swagger-ui.html` and `/v3/api-docs` in `prod` | `true` | Optional (`true` local & Compose / `false` in `prod`) |
| `PRISMA_DATABASE_URL` | MySQL URL used by Prisma Studio (`schema.prisma`) | `mysql://taskuser:taskpass@localhost:3306/taskdb` | Optional (only when running Prisma Studio; auto-set in Compose) |
| `COMPOSE_DB_NAME`, `COMPOSE_DB_USERNAME`, `COMPOSE_DB_PASSWORD`, `COMPOSE_DB_ROOT_PASSWORD` | Override default Compose `db` schema, user, password, and MySQL root password | `taskdb` / `taskuser` / `taskpass` / `rootpass` | Optional (Compose defaults) |
| `DB_HOST_PORT` / `PRISMA_STUDIO_PORT` | Host port mappings for Compose `db` and `prisma-studio` | `3307` / `5555` | Optional (`3307` / `5555`) |

---

## Ports and URLs Reference

| Resource | Local Maven (`./mvnw spring-boot:run`) | Docker Compose (`docker compose up`) | Render Production (`render.yaml`) |
|---|---|---|---|
| **Built-in Web Frontend** | `http://localhost:8080/` | `http://localhost:8080/` | `https://task-management-api-bza7.onrender.com/` |
| **Health Check** | `http://localhost:8080/health` | `http://localhost:8080/health` | `https://task-management-api-bza7.onrender.com/health` |
| **Users Endpoint** | `http://localhost:8080/api/users` | `http://localhost:8080/api/users` | `https://task-management-api-bza7.onrender.com/api/users` |
| **Tasks Endpoint** | `http://localhost:8080/api/tasks` | `http://localhost:8080/api/tasks` | `https://task-management-api-bza7.onrender.com/api/tasks` |
| **Swagger UI** | `http://localhost:8080/swagger-ui.html` | `http://localhost:8080/swagger-ui.html` | Disabled by default (`SPRINGDOC_ENABLED=false`) |
| **OpenAPI 3.1 Spec** | `http://localhost:8080/v3/api-docs` | `http://localhost:8080/v3/api-docs` | Disabled by default (`SPRINGDOC_ENABLED=false`) |
| **Prisma Studio (DB UI)** | `http://localhost:5555` *(when started via CLI)* | `http://localhost:5555` *(auto-started)* | Not deployed publicly (use local CLI/Workbench against Aiven) |
| **MySQL Server Port** | `3306` (`localhost`) | `3307` on host -> `3306` inside network (`db:3306`) | `18820` on Aiven Cloud (`sslMode=REQUIRED`) |
| **JaCoCo HTML Report** | `target/site/jacoco/index.html` | Generated inside Docker `build` stage; local via `./mvnw clean verify` | Uploaded as `jacoco-report` GitHub Actions artifact |

---

## CI (Continuous Integration)

All **5 GitHub Actions workflows** live in [.github/workflows/](.github/workflows) with `permissions: contents: read` and `concurrency` enabled to cancel outdated PR runs:

| Workflow | Trigger | Job ID | Steps & Verification |
|---|---|---|---|
| [commit-check.yml](.github/workflows/commit-check.yml) | `pull_request` (`opened`, `synchronize`, `reopened`) | `commit-messages` | Full checkout (`fetch-depth: 0`) -> verifies every non-merge commit subject matches `type(scope): message` (`<= 72` chars) |
| [pr-title-check.yml](.github/workflows/pr-title-check.yml) | `pull_request` (`opened`, `edited`, `synchronize`, `reopened`) | `pr-title` | Verifies PR title matches `type(scope): message` |
| [version-check.yml](.github/workflows/version-check.yml) | `pull_request` targeting `main` (`opened`, `synchronize`, `reopened`) | `version` | Checkout `fetch-depth: 0` -> parses `<project>/<version>` with Python `ElementTree` -> requires valid `MAJOR.MINOR.PATCH(-SNAPSHOT)` strictly higher (`sort -V`) than `origin/main` |
| [coverage.yml](.github/workflows/coverage.yml) | `pull_request` (`main`) & `push` (`main`) | `coverage` | Checkout -> Java 21 (`temurin`) + Maven cache -> `mvn -B verify` (enforces 100% LINE & BRANCH JaCoCo gate) -> uploads `target/site/jacoco/` as `jacoco-report` artifact |
| [sonarqube.yml](.github/workflows/sonarqube.yml) | `pull_request` (`main`, non-fork) & `push` (`main`) | `sonar` | Checkout (`fetch-depth: 0`) -> Java 21 + Maven cache -> if `SONAR_TOKEN` & `SONAR_*` vars exist, runs `mvn -B verify org.sonarsource.scanner.maven:sonar-maven-plugin:5.1.0.4751:sonar -Dsonar.qualitygate.wait=true` |

*(Note: No separate Checkstyle/SpotBugs/Docker build CI workflow currently exists; code quality is analyzed by SonarCloud and test/coverage gates run in `mvn -B verify`.)*

- **Branch Protection Status on `main`:** Not currently configured on GitHub (`Branch not protected`, verified via GitHub API). Checks run and report pass/fail status on PRs and `main`, and enabling a GitHub **Branch protection rule** on `main` requiring `commit-messages`, `pr-title`, `version`, `coverage`, and `sonar` will strictly block merges when any check fails.

```mermaid
flowchart TD
    EVENT["Pull Request / Push to main"] --> CC["commit-check.yml (PR)"]
    EVENT --> PT["pr-title-check.yml (PR)"]
    EVENT --> VC["version-check.yml (PR -> main)"]
    EVENT --> COV["coverage.yml (mvn -B verify + JaCoCo 100% + artifact)"]
    EVENT --> SQ["sonarqube.yml (mvn -B verify + SonarCloud Quality Gate)"]
```

---

## CD and Deployment

### How Deployment Works ([render.yaml](render.yaml))

[render.yaml](render.yaml) defines one Render Blueprint Web Service (`task-management-api`) using `runtime: docker`, `dockerfilePath: ./Dockerfile`, `plan: free`, and `healthCheckPath: /health`. Because Render does not host a managed MySQL service, the container connects externally to **Aiven Cloud MySQL 8.4** using TLS.

### Step-by-Step Deployment Procedure

1. **Provision Cloud MySQL (Aiven):**
   - Create a **MySQL 8.4** service on Aiven Cloud (database `defaultdb`), copy its Host, Port (`18820`), Username (`avnadmin`), and Password.
2. **Create Render Blueprint / Web Service:**
   - Connect your GitHub repository (`Mayur-k-s/TASK-MANAGEMENT-API`) on Render via **New -> Blueprint** using [render.yaml](render.yaml).
3. **Set Required Secrets in Render Dashboard -> Environment (`sync: false`):**
   - `DB_URL` = `jdbc:mysql://<aiven-host>:18820/defaultdb?sslMode=REQUIRED&serverTimezone=UTC`
   - `DB_USERNAME` = `avnadmin`
   - `DB_PASSWORD` = `<your Aiven password>`
   - `CORS_ALLOWED_ORIGINS` = `https://task-management-api-bza7.onrender.com,http://localhost:3000,http://localhost:8080` *(update if frontend origins differ)*
4. **How `PORT` & Health Check Work:**
   - Render injects `PORT` dynamically (e.g. `10000`). [application-prod.properties](src/main/resources/application-prod.properties#L2-L3) binds Tomcat to `0.0.0.0:${PORT:8080}` while [render.yaml](render.yaml#L7) configures `healthCheckPath: /health`.
5. **Auto-Deploy on Merge to `main`:**
   - Every push or merged PR on `main` triggers Render to rebuild [Dockerfile](Dockerfile) (`./mvnw -B clean verify` -> Alpine runtime), swap traffic once `GET /health` returns `200`, and serve the updated app.

### Free-Tier Limitations, Verification & Rollback

- **Free-tier spin-down:** Render's `free` plan sleeps after ~15 minutes of inactivity. The first request after sleep triggers a **cold start** (container boot + Spring context + HikariCP TLS handshake to Aiven), typically taking **~20–60 seconds**; subsequent requests respond normally.
- **Verify deployment:**
  ```bash
  curl -i https://task-management-api-bza7.onrender.com/health
  # Expected: HTTP/2 200 {"database":"UP","status":"UP"}
  ```
- **Rollback:** Use **Rollback to this deploy** on a previous green build in the Render Dashboard **Events** tab, or run `git revert <commit>` and push to `main` to trigger an automatic clean rebuild.

---

## Security and Configuration Notes

- **Secrets management:** Never commit `.env` or real database/Sonar passwords. Keep `.env` in both [.gitignore](.gitignore) and [.dockerignore](.dockerignore), and mark production secrets with `sync: false` in [render.yaml](render.yaml).
- **Fail-fast DB password:** `spring.datasource.password=${DB_PASSWORD}` intentionally omits a default so startup fails immediately if missing.
- **Transport encryption:** Cloud MySQL connections must specify `sslMode=REQUIRED`; Prisma Studio uses `sslaccept=accept_invalid_certs` when inspecting Aiven's CA-signed certificate without a local CA file.
- **CORS restriction:** [WebCorsConfig.java](src/main/java/com/taskmanager/config/WebCorsConfig.java) restricts cross-origin requests on `/api/**` strictly to origins listed in `CORS_ALLOWED_ORIGINS` (disallowed origins receive `403 Forbidden` on preflight).
- **Non-root container & error hiding:** `Dockerfile` runs as non-root user `app`; `application-prod.properties` sets `server.error.include-message=never`, `include-binding-errors=never`, `include-stacktrace=never`, and disables Swagger UI by default (`SPRINGDOC_ENABLED=false`); `GlobalExceptionHandler` logs DB/server tracebacks internally while returning safe JSON messages to clients.

---

## Troubleshooting

| Symptom / Error | Likely Cause | Fix |
|---|---|---|
| `Communications link failure` / `Connection refused` | Local MySQL is stopped or unreachable on `3306` | Start local MySQL (`brew services start mysql`) or run `docker compose up --build` |
| `Access denied` or `Could not resolve placeholder 'DB_PASSWORD'` | `.env` not sourced in shell, or wrong `DB_USERNAME`/`DB_PASSWORD` | Run `set -a && source .env && set +a` locally and verify credentials in `.env` / Render |
| `Authentication failed` or SSL error in Prisma Studio / Aiven JDBC | Missing TLS param on Aiven URL | Use `?sslMode=REQUIRED&serverTimezone=UTC` for `DB_URL` and `?sslaccept=accept_invalid_certs` for `PRISMA_DATABASE_URL` |
| `Bind for 0.0.0.0:8080 failed: port is already allocated` (or `5555`) | Standalone API container or local `npx prisma studio` already occupies `8080`/`5555` | Stop existing container/process (`docker stop task-management-api`) or override ports (`PORT=18080 PRISMA_STUDIO_PORT=15555 docker compose up --build`) |
| Render `/health` times out on first hit (`Operation timed out`) | Free-tier cold start after inactivity | Wait ~30–60s and retry `GET /health` |
| GitHub Actions `429 Too Many Requests` from Maven Central (`Coverage` / `SonarQube`) | Transient rate limit on `repo.maven.apache.org` hitting shared runner IPs | Re-run failed jobs in GitHub Actions |

---

## Future Improvements / Roadmap

- Add **pagination and multi-field sorting** (`Pageable`) for `/api/tasks` and `/api/users`
- Add **Flyway or Liquibase** versioned SQL migrations and switch production Hibernate to `spring.jpa.hibernate.ddl-auto=validate`
- Add **Spring Security + JWT** authentication/authorization and per-user task ownership enforcement
- Add **Testcontainers (MySQL 8.4)** slice/integration tests to verify real MySQL collation and constraint behavior alongside H2
- Configure **GitHub Branch Protection rules** on `main` requiring all 5 checks before merge, and upgrade `actions/setup-java@v4` to `v5` (Node 24 compatibility)

---

## Contributing, License, and Author

### Contributing

1. Create a feature/fix branch from `main`.
2. Follow Conventional Commits (`type(scope): message`, max 72 chars — enforced by [commit-check.yml](.github/workflows/commit-check.yml) and [pr-title-check.yml](.github/workflows/pr-title-check.yml)).
3. Bump `<version>` in [pom.xml](pom.xml#L16) above `main` (enforced by [version-check.yml](.github/workflows/version-check.yml)).
4. Ensure `./mvnw clean verify` passes with **100% JaCoCo line & branch coverage** before opening a PR.

### License

**Not specified** — no `LICENSE` file or `<licenses>` metadata is currently present in this repository.

### Author

- **Mayur** — [@Mayur-k-s](https://github.com/Mayur-k-s) · [TASK-MANAGEMENT-API](https://github.com/Mayur-k-s/TASK-MANAGEMENT-API)
