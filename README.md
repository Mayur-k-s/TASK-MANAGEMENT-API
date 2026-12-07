# Task Management API

A Spring Boot REST API for managing users and the tasks assigned to them. Records are persisted in local JSON files (`data/users.json` and `data/tasks.json`), so the application does not require an external database.

For a deep dive into execution traces, dependency injection, architectural trade-offs, and a Spring Boot annotation glossary, see [MASTER_GUIDE.md](MASTER_GUIDE.md).

## Features

- User CRUD operations (`POST`, `GET`, `PUT`, `DELETE`)
- Task CRUD operations (`POST`, `GET`, `PUT`, `DELETE`)
- One-to-many relationship between users and tasks (`userId`)
- Task filtering by `status`, `userId`, or both
- Request validation with field-level error messages (`@Valid`)
- Case-insensitive duplicate-email protection and user-task delete conflict protection
- Automatic whitespace trimming on user names
- Local JSON file persistence (`data/users.json`, `data/tasks.json`)
- Centralized JSON error responses (`400`, `404`, `405`, `409`, `415`, `500`)
- Interactive **Swagger UI** and OpenAPI 3.1 docs (`springdoc-openapi-starter-webmvc-ui`)
- Comprehensive **Postman collection** (79 requests covering main flows, edge cases, errors, and cleanup)

## Technology

| Component | Technology |
|---|---|
| Language | Java 27 |
| Framework | Spring Boot 4.1.2 |
| Web / API | Spring MVC + Embedded Tomcat |
| Validation | Jakarta Bean Validation (Hibernate Validator) |
| JSON | Jackson 3 (`tools.jackson`) |
| API Docs | SpringDoc OpenAPI / Swagger UI (`3.2.1`) |
| Build | Maven / Maven Wrapper (`mvnw`) |
| Test Tooling | Spring Boot Test (`pom.xml`), Postman Collection (`79` requests) |

## Getting Started

### Prerequisites

- JDK 27
- No external database or application server is required

### Run the application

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

The API starts at `http://localhost:8080`. The application name and server port can be configured in `src/main/resources/application.properties` or via environment variables (`SPRING_APPLICATION_NAME`, `SERVER_PORT`):

```bash
SERVER_PORT=9090 ./mvnw spring-boot:run
```

### Build

```bash
./mvnw clean package
java -jar target/task-management-api-0.0.1-SNAPSHOT.jar
```

Compile check:

```bash
./mvnw test-compile
```

*(Note: `spring-boot-starter-test` is declared in `pom.xml`, while automated API verification is currently provided via the Postman collection rather than JUnit classes in `src/test/`.)*

## Swagger UI & OpenAPI Docs

Once the application is running, interactive API documentation is available automatically:

- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **OpenAPI 3.1 JSON:** http://localhost:8080/v3/api-docs
- **OpenAPI 3.1 YAML:** http://localhost:8080/v3/api-docs.yaml

Jakarta Bean Validation rules (`required`, `maxLength`, `format`, `pattern`) are reflected automatically in the Swagger UI request schemas.

## Data Persistence

- Users are stored in `data/users.json`
- Tasks are stored in `data/tasks.json`
- Both repositories load existing records into synchronized in-memory lists on startup
- Records are assigned monotonically increasing numeric IDs automatically (`nextId = max(id) + 1`)
- Every `save` or `deleteById` rewrites the corresponding JSON file

Run the application from the project root so the relative `data/` paths resolve correctly.

## Project Structure

```text
task-management-api/
├── pom.xml
├── README.md
├── MASTER_GUIDE.md
├── mvnw / mvnw.cmd
├── data/
│   ├── users.json
│   └── tasks.json
├── postman/
│   └── Task-Management-API.postman_collection.json
└── src/main/
    ├── java/com/taskmanager/
    │   ├── TaskManagerApplication.java
    │   ├── controller/          # UserController, TaskController
    │   ├── dto/
    │   │   ├── request/         # Create/Update/Patch request records
    │   │   └── response/        # Create/Read response records
    │   ├── exception/
    │   │   ├── GlobalExceptionHandler.java
    │   │   ├── checked/         # TaskExportException
    │   │   └── unchecked/       # ApiException, ResourceNotFoundException, EmailConflictException, UserTaskConflictException
    │   ├── mapper/              # UserMapper, TaskMapper helpers
    │   ├── model/               # User, Task, TaskStatus
    │   ├── repository/          # JSON-backed storage
    │   └── service/             # Business rules and orchestration
    └── resources/
        └── application.properties
```

## API Overview

Base URL: `http://localhost:8080`

### Users

| Method | Endpoint | Success | Response Body |
|---|---|---|---|
| `POST` | `/api/users` | `201 Created` | `CreateUserResponse` (`id`, `name`, `email`) |
| `GET` | `/api/users` | `200 OK` | `List<UserResponse>` |
| `GET` | `/api/users/{id}` | `200 OK` | `UserResponse` |
| `PUT` | `/api/users/{id}` | `200 OK` | `UserResponse` |
| `DELETE` | `/api/users/{id}` | `204 No Content` | Empty body |

Create or update a user:

```json
{
  "name": "Mayur",
  "email": "mayur@example.com"
}
```

### Tasks

| Method | Endpoint | Success | Response Body |
|---|---|---|---|
| `POST` | `/api/tasks` | `201 Created` | `CreateTaskResponse` (`id`, `title`, `description`, `status`, `userId`) |
| `GET` | `/api/tasks` | `200 OK` | `List<TaskResponse>` |
| `GET` | `/api/tasks/{id}` | `200 OK` | `TaskResponse` |
| `PUT` | `/api/tasks/{id}` | `200 OK` | `TaskResponse` |
| `DELETE` | `/api/tasks/{id}` | `204 No Content` | Empty body |

Create a task:

```json
{
  "title": "Write README",
  "description": "Document the API",
  "status": "TODO",
  "userId": 1
}
```

- On `POST /api/tasks`, `description` and `status` are optional (`status` defaults to `TODO` when omitted or `null`).
- On `PUT /api/tasks/{id}`, `status` is **required** (`@NotNull`), `description` is optional (can be cleared to `null`), and `userId` can reassign the task to another existing user.

### Task Statuses

- `TODO`
- `IN_PROGRESS`
- `DONE`

*(Enum values are case-sensitive.)*

### Filtering Tasks

| Query | Example | Result |
|---|---|---|
| All tasks | `GET /api/tasks` | All stored tasks |
| Status | `GET /api/tasks?status=DONE` | Tasks with `DONE` status |
| User | `GET /api/tasks?userId=1` | Tasks belonging to user `1` |
| Status and user | `GET /api/tasks?status=TODO&userId=1` | Tasks matching both filters |

- Empty query params (`?status=&userId=`) are treated as unfiltered.
- Unknown `userId` values or valid combinations with no matches return `200 OK` with `[]`.
- Invalid `status` values (e.g. `FINISHED`, `todo`) or non-numeric `userId` values return `400 Bad Request`.

## Request Validation

### User (`CreateUserRequest` / `UpdateUserRequest`)

| Field | Required | Rules |
|---|---|---|
| `name` | Yes (`@NotBlank`) | Max `100` characters (checked before trimming), must contain at least one Unicode letter (`\p{L}`); leading/trailing spaces are trimmed when stored |
| `email` | Yes (`@NotBlank`) | Valid email format (`@Email`, no surrounding spaces), max `254` characters, unique case-insensitively |

### Task (`CreateTaskRequest` / `UpdateTaskRequest`)

| Field | Required | Rules |
|---|---|---|
| `title` | Yes (`@NotBlank`) | Max `100` characters |
| `description` | No | Optional (`null` or empty allowed); max `500` characters when provided |
| `status` | Optional on `POST`, **Yes** on `PUT` | Must be `TODO`, `IN_PROGRESS`, or `DONE` |
| `userId` | Yes (`@NotNull`) | Must reference an existing user |

## Business Rules

- A task cannot be created or updated unless its `userId` identifies an existing user (`404 Not Found`)
- Updating a user checks `404` for the user ID first, and allows keeping the user's own email (case-insensitively) without triggering a `409` conflict
- Creating or updating a user with an email already used by another user (case-insensitive) returns `409 Conflict`
- A user cannot be deleted while any task references that user's ID (`409 Conflict`)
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

- Malformed JSON, missing request bodies, and invalid enum values in JSON bodies return `400 Bad Request` listing valid statuses.
- Invalid path/query parameter types (e.g. `/api/users/abc`, `?status=FINISHED`) return `400 Bad Request`.
- Unsupported HTTP methods (e.g. `PATCH`) return `405 Method Not Allowed`, and unsupported `Content-Type` headers return `415 Unsupported Media Type`.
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
  -d '{"title":"Write README","description":"Document the API","status":"TODO","userId":1}'
```

List / filter tasks:

```bash
curl 'http://localhost:8080/api/tasks'
curl 'http://localhost:8080/api/tasks?status=TODO&userId=1'
```

Update a task:

```bash
curl -X PUT http://localhost:8080/api/tasks/1 \
  -H 'Content-Type: application/json' \
  -d '{"title":"Write README","description":"Completed","status":"DONE","userId":1}'
```

Delete a task, then its user:

```bash
curl -X DELETE http://localhost:8080/api/tasks/1
curl -X DELETE http://localhost:8080/api/users/1
```

## Postman

1. Start the application (`./mvnw spring-boot:run`).
2. Import `postman/Task-Management-API.postman_collection.json` into Postman.
3. Confirm the `baseUrl` collection variable is `http://localhost:8080`.
4. Run the **entire collection** in order using the Collection Runner.

The collection contains **79 requests** across 4 folders:
- **1. Users - Main & Edge Cases** (10 requests): create, whitespace trimming & Unicode letters, 100/254 boundary lengths, list, get, update keeping own email (same & changed case), update email, delete without tasks, verify `404`.
- **2. Tasks - Main & Edge Cases** (16 requests): omitted/null status defaulting to `TODO`, explicit `IN_PROGRESS`/`DONE`, 100/500 boundary lengths, search by status/user/both/empty/unknown user, get, update, reassign task & clear description.
- **3. Error & Validation Cases** (43 requests): `400` validation & boundary overflow, malformed/empty JSON, invalid/lowercase enum & type mismatches, `405` unsupported `PATCH`, `415` `text/plain`, `404` missing resources/routes, `409` duplicate email (exact & case-insensitive) & delete-user-with-tasks conflict.
- **4. Cleanup & Verification** (10 requests): deletes all test tasks and users created during the run and verifies `404` afterward.

## Architecture

```text
HTTP Request
    -> Controller (HTTP mapping & @Valid DTOs)
    -> Service (business rules & ownership checks)
    -> Repository (synchronized in-memory list + JSON file I/O)
    -> data/users.json & data/tasks.json
```

- Controllers handle HTTP routing, status codes, and Bean Validation (`@Valid`)
- Services enforce ownership, email uniqueness, and conflict rules
- Repositories perform thread-safe (`synchronized`) file-backed CRUD operations
- `GlobalExceptionHandler` (`@RestControllerAdvice`) translates exceptions into consistent JSON error payloads
- Circular dependencies are avoided by having `UserService` use `TaskRepository` directly rather than `TaskService`

See [MASTER_GUIDE.md](MASTER_GUIDE.md) for detailed file-by-file traces, DI ordering, and annotation definitions.

## Limitations

- JSON files are not suitable for concurrent multi-instance deployments
- Every write rewrites the entire data file
- There is no authentication or authorization
- There is no database-level foreign-key or unique constraint
- List endpoints do not support pagination
- `PatchUserRequest`, `PatchTaskRequest`, `UserMapper`, and `TaskMapper` are present in the codebase but currently unused by controllers/services
