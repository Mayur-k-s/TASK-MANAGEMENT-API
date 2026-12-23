# Task Management API — Master Architecture, Execution Flow & Reference Guide

A complete end-to-end guide for tracing every file, class, HTTP request, Spring Boot annotation, dependency, and architectural decision in `task-management-api`.

---

## Table of Contents

1. [High-Level Architecture](#1-high-level-architecture)
2. [How Dependencies Are Installed & Resolved (`pom.xml`)](#2-how-dependencies-are-installed--resolved-pomxml)
3. [Startup, Component Scanning & Dependency Injection](#3-startup-component-scanning--dependency-injection)
4. [File-by-File & Class-by-Class Breakdown](#4-file-by-file--class-by-class-breakdown)
5. [End-to-End Execution & Data Flow for Every Action](#5-end-to-end-execution--data-flow-for-every-action)
6. [Error & Exception Handling Flow](#6-error--exception-handling-flow)
7. [Architectural Decisions & Design Trade-offs](#7-architectural-decisions--design-trade-offs)
8. [Glossary: Spring Boot, Jakarta, Jackson & Java Keywords/Annotations/Imports](#8-glossary-spring-boot-jakarta-jackson--java-keywordsannotationsimports)
9. [How Postman & Swagger UI Fit In](#9-how-postman--swagger-ui-fit-in)

---

## 1. High-Level Architecture

This project uses a **3-layer Spring Boot REST architecture** backed by local JSON files instead of a relational database:

```text
Client (Postman / Swagger UI / curl)
   │  HTTP Request (JSON / Query / Path params)
   ▼
Embedded Tomcat (Port 8080) -> DispatcherServlet (Spring MVC)
   │
   ├─► Jackson 3 (deserializes JSON body -> Request DTO record)
   ├─► Jakarta Bean Validation (@Valid checks DTO constraints)
   │       └─ if invalid / unreadable / bad type ─► GlobalExceptionHandler -> 400 JSON
   ▼
Controller Layer (UserController / TaskController)
   │  Passes validated DTO + path/query args
   ▼
Service Layer (UserService / TaskService)
   │  Enforces business rules (email uniqueness, user exists, no tasks on delete)
   │       └─ if rule fails ─► throws ApiException (404 / 409) ─► GlobalExceptionHandler
   ▼
Repository Layer (UserRepository / TaskRepository)
   │  In-memory ArrayList + synchronized CRUD + nextId counter
   ▼
File Storage (data/users.json & data/tasks.json)
```

```mermaid
flowchart LR
    Client["Client (Postman / Swagger UI)"] -->|HTTP + JSON| Tomcat["Tomcat & DispatcherServlet"]
    Tomcat -->|Jackson + @Valid| Ctrl["Controllers (UserController / TaskController)"]
    Ctrl -->|DTOs| Svc["Services (UserService / TaskService)"]
    Svc -->|Entities| Repo["Repositories (UserRepository / TaskRepository)"]
    Repo -->|Read / Rewrite| Files[("data/users.json & data/tasks.json")]
    Tomcat -.->|On Exception| Advice["GlobalExceptionHandler (@RestControllerAdvice)"]
    Ctrl -.->|On ApiException| Advice
```

---

## 2. How Dependencies Are Installed & Resolved (`pom.xml`)

### How Maven Installs Dependencies
1. **Maven Wrapper (`cd backend && ./mvnw` / `mvnw.cmd`) or `mvn`:** Reads [pom.xml](backend/pom.xml) inside `backend/`.
2. **Parent POM (`spring-boot-starter-parent:4.1.2`):** Provides managed dependency versions (Spring Boot `4.1.2`, Spring Framework 7, Tomcat 11, Jackson 3, Hibernate Validator, JUnit 5) and compiler settings (`java.version = 27`) so individual starters don't need explicit `<version>` tags.
3. **Local Cache (`~/.m2/repository/`):** On first build/run, Maven downloads `.jar` files from Maven Central into `~/.m2/repository/` and reuses them on later runs.
4. **Build & Run (`spring-boot-maven-plugin`):** Compiles `.java` files into `target/classes/`, puts all dependency JARs on the runtime classpath, and launches `TaskManagerApplication.main()`.

### Dependencies in `pom.xml`

| Dependency | What It Installs & Enables |
|---|---|
| `spring-boot-starter-webmvc` | Spring MVC (`DispatcherServlet`, `@RestController`), embedded Apache Tomcat web server, and Jackson 3 JSON serializer/deserializer (`tools.jackson.*`). |
| `spring-boot-starter-validation` | Jakarta Bean Validation API (`@Valid`, `@NotBlank`, `@NotNull`, `@Size`, `@Email`, `@Pattern`) + Hibernate Validator runtime engine. |
| `springdoc-openapi-starter-webmvc-ui` (`3.2.1`) | SpringDoc for Spring Boot 4: auto-scans controllers + Jakarta validation annotations and serves `/v3/api-docs` (OpenAPI 3.1 JSON) and `/swagger-ui.html`. |
| `spring-boot-starter-test` (`scope: test`) | JUnit 5, Spring Test / `MockMvc`, AssertJ, Mockito for automated tests (excluded from final production JAR). |

### Configuration (`backend/src/main/resources/application.properties`)
- `spring.application.name=${SPRING_APPLICATION_NAME:task-management-api}` — names the Spring Boot app (`task-management-api` unless `SPRING_APPLICATION_NAME` env var overrides it).
- `server.port=${SERVER_PORT:8080}` — sets the HTTP port (`8080` by default, or overridden via `cd backend && SERVER_PORT=9090 ./mvnw spring-boot:run`).

---

## 3. Startup, Component Scanning & Dependency Injection

### What Happens When You Run `mvn spring-boot:run`
1. `TaskManagerApplication.main(String[] args)` executes `SpringApplication.run(TaskManagerApplication.class, args)`.
2. `@SpringBootApplication` triggers three behaviors:
   - **Auto-configuration:** Sees `spring-boot-starter-webmvc` → configures embedded Tomcat, `DispatcherServlet`, and Jackson `JsonMapper`; sees `spring-boot-starter-validation` → configures `Validator` for `@Valid`; sees `springdoc-openapi-starter-webmvc-ui` → registers `/v3/api-docs` and `/swagger-ui.html`.
   - **Component scanning:** Scans `com.taskmanager` and all subpackages (`controller`, `service`, `repository`, `mapper`, `exception`) for stereotype beans (`@RestController`, `@Service`, `@Repository`, `@Component`, `@RestControllerAdvice`).
   - **IoC Container (ApplicationContext):** Instantiates singleton beans in dependency order and injects dependencies automatically via constructors.

### Dependency Injection (DI) Graph

Spring uses **constructor injection**: when a bean class has a single constructor, Spring automatically resolves its parameters from the IoC container without needing `@Autowired`.

```text
Creation order inside Spring IoC Container:
  1. UserRepository()                        <-- no dependencies; loads data/users.json in constructor
  2. TaskRepository()                        <-- no dependencies; loads data/tasks.json in constructor
  3. UserMapper(), TaskMapper()              <-- no dependencies (@Component singletons)
  4. UserService(UserRepository, TaskRepository)
  5. TaskService(TaskRepository, UserService)
  6. UserController(UserService)
  7. TaskController(TaskService)
  8. GlobalExceptionHandler()                <-- registered as @RestControllerAdvice
```

**Why `UserService` injects `TaskRepository` instead of `TaskService`:**
- `TaskService` needs `UserService` (to verify `userId` exists when creating/updating tasks).
- `UserService` needs task data (to block `DELETE /api/users/{id}` if tasks still belong to that user).
- If `UserService` injected `TaskService`, Spring would fail at startup with a **circular dependency** (`TaskService -> UserService -> TaskService`). Injecting `TaskRepository` directly into `UserService` keeps the graph strictly acyclic (`TaskService -> UserService -> TaskRepository`).

---

## 4. File-by-File & Class-by-Class Breakdown

### Entry Point & Config
| File | Role |
|---|---|
| `backend/src/main/java/com/taskmanager/TaskManagerApplication.java` | Entry point (`main` + `@SpringBootApplication`). Boots Spring Context and Tomcat. |
| `backend/src/main/resources/application.properties` | Configures app name and server port with environment-variable fallbacks. |
| `backend/pom.xml` | Maven build descriptor, Java 27 target, Spring Boot `4.1.2` parent, and dependencies. |

### Controllers (`com.taskmanager.controller`)
Controllers handle HTTP routing, parameter extraction, `@Valid` triggering, HTTP status codes, and returning DTOs. They contain **zero** business rules or file logic.

| File | Endpoints & Behavior |
|---|---|
| `UserController.java` | `@RestController` mapped to `/api/users`. Exposes `GET /api/users` (`200`), `GET /api/users/{id}` (`200`), `POST /api/users` (`201`, returns `CreateUserResponse`), `PUT /api/users/{id}` (`200`, returns `UserResponse`), `DELETE /api/users/{id}` (`204`, `void`). |
| `TaskController.java` | `@RestController` mapped to `/api/tasks`. Exposes `GET /api/tasks` with optional `@RequestParam` `status` and `userId` (`200`), `GET /api/tasks/{id}` (`200`), `POST /api/tasks` (`201`, returns `CreateTaskResponse`), `PUT /api/tasks/{id}` (`200`, returns `TaskResponse`), `DELETE /api/tasks/{id}` (`204`, `void`). |

### Request & Response DTOs (`com.taskmanager.dto`)
All DTOs are immutable Java `record`s. Validation annotations live on **request DTOs**, keeping internal domain models clean.

| File | Purpose & Validation Rules |
|---|---|
| `dto/request/CreateUserRequest.java` | Input for `POST /api/users`: `name` (`@NotBlank`, `@Size(max = 100)`, `@Pattern` requiring at least one `\p{L}` Unicode letter), `email` (`@NotBlank`, `@Email`, `@Size(max = 254)`). |
| `dto/request/UpdateUserRequest.java` | Input for `PUT /api/users/{id}`: identical validation rules to `CreateUserRequest`. |
| `dto/request/CreateTaskRequest.java` | Input for `POST /api/tasks`: `title` (`@NotBlank`, `@Size(max = 100)`), `description` (optional, `@Size(max = 500)`), `status` (optional `TaskStatus`, defaults to `TODO`), `userId` (`@NotNull`). |
| `dto/request/UpdateTaskRequest.java` | Input for `PUT /api/tasks/{id}`: same as `CreateTaskRequest` **except** `status` has `@NotNull(message = "status is required")`. |
| `dto/request/PatchUserRequest.java` | Optional-field DTO for partial user updates (`@Size`, `@Pattern`, `@Email` without `@NotBlank`). **Note:** No `@PatchMapping` exists in `UserController`, so this DTO is currently unused. |
| `dto/request/PatchTaskRequest.java` | Optional-field DTO for partial task updates (`@Size` without `@NotBlank`/`@NotNull`). **Note:** No `@PatchMapping` exists in `TaskController`, so this DTO is currently unused. |
| `dto/response/CreateUserResponse.java` | Output record `(id, name, email)` for `POST /api/users` with static `from(User)` factory method. |
| `dto/response/UserResponse.java` | Output record `(id, name, email)` for user reads and updates with static `from(User)` factory method. |
| `dto/response/CreateTaskResponse.java` | Output record `(id, title, description, status, userId)` for `POST /api/tasks` with static `from(Task)` factory method. |
| `dto/response/TaskResponse.java` | Output record `(id, title, description, status, userId)` for task reads and updates with static `from(Task)` factory method. |

### Services (`com.taskmanager.service`)
Services own business rules, cross-entity validation, data normalization, and orchestration between repositories.

| File | Responsibilities |
|---|---|
| `UserService.java` | `getAll()`, `getById(id)`, `create(CreateUserRequest)`, `update(id, UpdateUserRequest)`, `delete(id)`. Trims `name`, enforces case-insensitive email uniqueness (`checkEmailNotTaken` excludes `ownId` on updates), verifies user exists (`ResourceNotFoundException`), and blocks deletion if any task references `id` (`UserTaskConflictException`). |
| `TaskService.java` | `search(status, userId)`, `getById(id)`, `create(CreateTaskRequest)`, `update(id, UpdateTaskRequest)`, `delete(id)`. Validates owner existence via `userService.getById(request.userId())`, defaults null `status` to `TaskStatus.TODO` on create, and filters tasks in-memory with Java Streams. |

### Repositories & Storage (`com.taskmanager.repository` & `data/`)
Repositories manage in-memory lists, thread safety (`synchronized`), monotonically increasing IDs, and JSON file persistence via Jackson 3 `JsonMapper`.

| File | Responsibilities |
|---|---|
| `UserRepository.java` | Reads `data/users.json` on startup, tracks `nextId = max(id) + 1`, provides synchronized `findAll()`, `findById(id)`, `save(User)` (insert when `id == null`, replace when `id != null`), and `deleteById(id)`. Every `save` or `deleteById` rewrites `data/users.json`. |
| `TaskRepository.java` | Same JSON-backed CRUD pattern against `data/tasks.json`, plus `exportJsonTo(Path destination)` which throws the checked `TaskExportException` if exporting fails. |
| `data/users.json` & `data/tasks.json` | JSON array files storing persisted `User` and `Task` records. Resolved relative to the working directory when the app launches. |

### Domain Models (`com.taskmanager.model`)
| File | Definition |
|---|---|
| `User.java` | `public record User(Long id, String name, String email)` — internal stored representation. |
| `Task.java` | `public record Task(Long id, String title, String description, TaskStatus status, Long userId)` — `userId` forms a many-to-one link to `User.id`. |
| `TaskStatus.java` | `public enum TaskStatus { TODO, IN_PROGRESS, DONE }`. |

### Mappers (`com.taskmanager.mapper`)
| File | Status & Role |
|---|---|
| `UserMapper.java` | `@Component` helper converting between `CreateUserRequest`/`UpdateUserRequest`, `User`, and `UserResponse`. **Note:** Currently unused by `UserService` (which constructs `User` inline and calls `UserResponse.from(...)` / `CreateUserResponse.from(...)`). |
| `TaskMapper.java` | `@Component` helper converting between `CreateTaskRequest`/`UpdateTaskRequest`, `Task`, and `TaskResponse`. **Note:** Currently unused by `TaskService` (which uses private `toTask(...)` methods and `TaskResponse.from(...)` / `CreateTaskResponse.from(...)`). |

### Exceptions & Global Error Handling (`com.taskmanager.exception`)
| File | Type & Behavior |
|---|---|
| `GlobalExceptionHandler.java` | `@RestControllerAdvice` intercepting exceptions across all controllers and converting them into uniform JSON (`status`, `message`, and `errors` for validation). |
| `exception/unchecked/ApiException.java` | Base `RuntimeException` holding an `HttpStatus` (`getStatus()`). |
| `exception/unchecked/ResourceNotFoundException.java` | Extends `ApiException` with `404 NOT_FOUND` (`"<Resource> <id> not found"`). |
| `exception/unchecked/EmailConflictException.java` | Extends `ApiException` with `409 CONFLICT` (`"Email <email> is already used"`). |
| `exception/unchecked/UserTaskConflictException.java` | Extends `ApiException` with `409 CONFLICT` (`"User <id> still has tasks; delete them first"`). |
| `exception/checked/TaskExportException.java` | Checked `Exception` thrown by `TaskRepository.exportJsonTo(...)`; handled in `GlobalExceptionHandler` with `500`. |

---

## 5. End-to-End Execution & Data Flow for Every Action

### A. Create User — `POST /api/users`
1. Client sends JSON `{"name": "  Mayur  ", "email": "mayur@example.com"}` with `Content-Type: application/json`.
2. Jackson deserializes body into `CreateUserRequest`. (Malformed JSON / missing body triggers `HttpMessageNotReadableException` → `400`.)
3. Spring triggers `@Valid` on `CreateUserRequest`: checks `@NotBlank`, `@Size`, `@Pattern`, `@Email`. (Any violation triggers `MethodArgumentNotValidException` → `400` with `errors` map.)
4. `UserController.create(request)` delegates to `UserService.create(request)`.
5. `UserService.create`:
   - Calls `checkEmailNotTaken(request.email(), null)`: loops over `users.findAll()` and compares `u.email().equalsIgnoreCase(email)`. Since `ownId` is `null`, `!u.id().equals(null)` is always `true`; any match throws `EmailConflictException` (`409`).
   - Calls `users.save(new User(null, request.name().trim(), request.email()))`.
6. `UserRepository.save(user)`:
   - Synchronized lock acquired.
   - Because `user.id() == null`, assigns `nextId++` and appends to `users` list.
   - Calls `writeFile()`, creating `data/` if missing and writing the full `users` list to `data/users.json`.
   - Returns saved `User`.
7. `UserService.create` wraps it via `CreateUserResponse.from(saved)`.
8. `@ResponseStatus(HttpStatus.CREATED)` causes Spring MVC to serialize `CreateUserResponse` as JSON with status **`201 Created`**.

### B. List Users — `GET /api/users`
1. `UserController.getAll()` → `UserService.getAll()`.
2. `users.findAll()` returns a defensive copy (`new ArrayList<>(users)`) under synchronization.
3. `UserService` maps each `User` via `UserResponse::from` into `List<UserResponse>`.
4. Spring serializes the JSON array with **`200 OK`**.

### C. Get User by ID — `GET /api/users/{id}`
1. Spring converts `{id}` path segment to `Long`. (Non-numeric segment like `abc` triggers `MethodArgumentTypeMismatchException` → `400`.)
2. `UserController.getById(id)` → `UserService.getById(id)` → `find(id)`.
3. `UserRepository.findById(id)` streams `users` for matching `id`.
4. If absent, `find(id)` throws `ResourceNotFoundException("User", id)` → `GlobalExceptionHandler.handleApi` → **`404 Not Found`**.
5. If found, returns `UserResponse.from(user)` → **`200 OK`**.

### D. Update User — `PUT /api/users/{id}`
1. Jackson deserializes JSON → `UpdateUserRequest`; `@Valid` validates `name` and `email`.
2. `UserController.update(id, request)` → `UserService.update(id, request)`.
3. `UserService.update`:
   - First calls `find(id)` → **`404` if user doesn't exist** (checked *before* email conflict!).
   - Calls `checkEmailNotTaken(request.email(), id)` → skips any record where `u.id().equals(id)` so the user can keep their own email (even with changed casing), while rejecting another user's email case-insensitively with **`409`**.
   - Calls `users.save(new User(id, request.name().trim(), request.email()))`.
4. `UserRepository.save` locates index where `users.get(i).id().equals(id)`, replaces element in `users`, rewrites `data/users.json`, and returns updated `User`.
5. Returns `UserResponse.from(saved)` → **`200 OK`**.

### E. Delete User — `DELETE /api/users/{id}`
1. `UserController.delete(id)` → `UserService.delete(id)`.
2. `find(id)` ensures user exists (`404` if missing).
3. Scans `tasks.findAll().stream().anyMatch(t -> t.userId().equals(id))`.
   - If `true`, throws `UserTaskConflictException(id)` → **`409 Conflict`**.
4. Otherwise calls `users.deleteById(id)` → removes from `users` list and rewrites `data/users.json`.
5. `@ResponseStatus(HttpStatus.NO_CONTENT)` returns **`204 No Content`** with an empty body.

### F. Create Task — `POST /api/tasks`
1. Jackson deserializes JSON → `CreateTaskRequest` (if `status` is an invalid string such as `"FINISHED"` or `"todo"`, Jackson throws `HttpMessageNotReadableException` → **`400`**).
2. `@Valid` verifies `title` (`@NotBlank`, max `100`), `description` (max `500`), `userId` (`@NotNull`).
3. `TaskController.create(request)` → `TaskService.create(request)`.
4. `TaskService.create`:
   - Calls `userService.getById(request.userId())` to verify owner exists (**`404`** if missing).
   - Calls `toTask(null, request)` which defaults `status == null` to `TaskStatus.TODO`.
   - Calls `tasks.save(...)` → assigns `nextId++`, appends to `tasks`, rewrites `data/tasks.json`.
   - Returns `CreateTaskResponse.from(saved)`.
5. `@ResponseStatus(HttpStatus.CREATED)` returns **`201 Created`** with JSON body.

### G. Search / List Tasks — `GET /api/tasks` (optional `status`, `userId`)
1. Spring binds optional `@RequestParam` values:
   - Omitted or empty (`?status=&userId=`) binds as `null`.
   - Invalid enum (`?status=FINISHED`, `?status=todo`) or non-numeric `userId` (`?userId=abc`) triggers `MethodArgumentTypeMismatchException` → **`400`**.
2. `TaskController.search(status, userId)` → `TaskService.search(status, userId)`.
3. `tasks.findAll().stream()` applies both filters:
   - `.filter(t -> status == null || t.status() == status)`
   - `.filter(t -> userId == null || t.userId().equals(userId))`
4. Maps remaining tasks via `TaskResponse::from` → **`200 OK`**. *(Note: unknown numeric `userId` like `999999` simply matches nothing and returns `[]`, not `404`.)*

### H. Get Task by ID — `GET /api/tasks/{id}`
1. `TaskController.getById(id)` → `TaskService.getById(id)` → `find(id)`.
2. Returns `TaskResponse` (**`200 OK`**) or throws `ResourceNotFoundException("Task", id)` (**`404`**).

### I. Update Task — `PUT /api/tasks/{id}`
1. Jackson + `@Valid` validate `UpdateTaskRequest` (unlike `CreateTaskRequest`, **`status` is `@NotNull` and mandatory**).
2. `TaskController.update(id, request)` → `TaskService.update(id, request)`.
3. `TaskService.update`:
   - Calls `find(id)` first → **`404` "Task \<id\> not found"** if missing.
   - Calls `userService.getById(request.userId())` second → **`404` "User \<userId\> not found"** if new owner doesn't exist (supports reassigning a task to another valid user).
   - Calls `tasks.save(toTask(id, request))` → replaces task in `tasks` list and rewrites `data/tasks.json`.
4. Returns `TaskResponse.from(saved)` → **`200 OK`**.

### J. Delete Task — `DELETE /api/tasks/{id}`
1. `TaskController.delete(id)` → `TaskService.delete(id)`.
2. Calls `find(id)` (`404` if missing), then `tasks.deleteById(id)` → removes task and rewrites `data/tasks.json`.
3. Returns **`204 No Content`** with an empty body.

---

## 6. Error & Exception Handling Flow

Whenever an error occurs before or inside a controller, Spring routes the exception to `GlobalExceptionHandler` (`@RestControllerAdvice`) and logs `500` errors via SLF4J `Logger`:

| Exception | Cause | Handler Method | HTTP & JSON Response |
|---|---|---|---|
| `MethodArgumentNotValidException` | `@Valid` fails (`@NotBlank`, `@NotNull`, `@Size`, `@Email`, `@Pattern`) | `handleValidation` | `400` `{"status": 400, "message": "Validation failed", "errors": {"field": "msg1; msg2"}}` |
| `HttpMessageNotReadableException` | Empty body, syntax error in JSON, or invalid `TaskStatus` enum in body | `handleUnreadable` | `400` `{"status": 400, "message": "Request body is missing, not valid JSON, or has a bad value. Valid statuses: [TODO, IN_PROGRESS, DONE]"}` |
| `MethodArgumentTypeMismatchException` | Bad path or query param (e.g. `/api/tasks/abc`, `?status=FINISHED`, `?userId=abc`) | `handleTypeMismatch` | `400` `{"status": 400, "message": "Invalid value '...' for parameter '...'"}` |
| `ApiException` (`ResourceNotFoundException`, `EmailConflictException`, `UserTaskConflictException`) | Missing user/task (`404`), duplicate email (`409`), deleting user with tasks (`409`) | `handleApi` | `404` or `409` `{"status": <code>, "message": "<ex.getMessage()>"}` |
| `TaskExportException` | Checked I/O failure during `exportJsonTo(...)` | `handleTaskExport` | `500` `{"status": 500, "message": "<ex.getMessage()>"}` |
| Spring `ErrorResponse` exceptions (via `handleOther`) | Wrong HTTP method like `PATCH` (`405`), bad `Content-Type` like `text/plain` (`415`), unknown route (`404`) | `handleOther` | Preserves Spring's status code + detail `{"status": <code>, "message": "<detail>"}` |
| Any other `Exception` | Unexpected server bug / runtime error | `handleOther` | Logs stack trace (`log.error("Unexpected error", ex)`) and returns `500` `{"status": 500, "message": "Something went wrong on the server"}` |

**Important Validation/Lookup Order Precedence:**
1. Body readability / enum deserialization (`400`) runs **first**.
2. `@Valid` annotation validation (`400`) runs **second**, before entering the controller/service method body (so blank `title` + missing `userId: 999999` yields `400`, not `404`).
3. Service lookup of target resource ID (`404`) runs **third** (so `PUT /api/users/999999` with an existing email returns `404`, not `409`; `PUT /api/tasks/999999` with `userId: 999999` returns `Task 999999 not found`, not `User 999999 not found`).
4. Cross-entity lookup / conflict rules (`404` owner missing, `409` email or task conflict) run **fourth**.

---

## 7. Architectural Decisions & Design Trade-offs

1. **Layered Architecture (`Controller -> Service -> Repository`):**
   - Keeps HTTP concerns (`@RequestBody`, `@ResponseStatus`, status codes) isolated from business rules (`UserService`, `TaskService`) and persistence (`UserRepository`, `TaskRepository`).
2. **Java `record`s for Models & DTOs:**
   - Eliminates boilerplate constructors, getters, `equals`, `hashCode`, and `toString`, and guarantees immutability across layers.
3. **Separate DTOs per Operation (`Create*Request`, `Update*Request`, `Create*Response`, `*Response`):**
   - Prevents clients from injecting internal fields like `id` in request bodies and lets create vs. update differ cleanly (`status` is optional on `CreateTaskRequest` but `@NotNull` on `UpdateTaskRequest`).
   - *Codebase note:* `UserMapper` / `TaskMapper` and `PatchUserRequest` / `PatchTaskRequest` exist in the repository from refactoring/future expansion, while services currently map DTOs directly and no `PATCH` endpoints are wired yet.
4. **JSON File Persistence with `synchronized` In-Memory Lists:**
   - Zero database setup required (`data/users.json`, `data/tasks.json`).
   - `synchronized` prevents concurrent request races within a single JVM process.
   - *Trade-off:* Rewrites the entire JSON file on each write and does not support multi-instance horizontal scaling or database-level foreign keys/transactions.
5. **Unchecked `ApiException` Hierarchy vs. Checked Exceptions:**
   - Domain rule failures (`ResourceNotFoundException`, `EmailConflictException`, `UserTaskConflictException`) extend `RuntimeException` via `ApiException` so service signatures stay clean while `GlobalExceptionHandler` turns them into `404`/`409` responses.
   - Recoverable export I/O errors (`TaskExportException`) use checked `Exception`s so callers are forced by the compiler to handle them.
6. **Centralized `@RestControllerAdvice` (`GlobalExceptionHandler`):**
   - Guarantees every error—from bad JSON to domain conflicts—returns the same `{status, message}` JSON structure instead of mixed Tomcat/Whitelabel HTML pages.

---

## 8. Glossary: Spring Boot, Jakarta, Jackson & Java Keywords/Annotations/Imports

### Spring Boot & Core Stereotypes
- `@SpringBootApplication` (`org.springframework.boot.autoconfigure.SpringBootApplication`): Combines `@Configuration`, `@EnableAutoConfiguration`, and `@ComponentScan`. Marks the main class and triggers scanning of `com.taskmanager.*`.
- `SpringApplication.run(...)` (`org.springframework.boot.SpringApplication`): Starts the Spring IoC container, creates all beans, and launches embedded Tomcat.
- `@Service` (`org.springframework.stereotype.Service`): Marks a Spring-managed business-logic bean (`UserService`, `TaskService`).
- `@Repository` (`org.springframework.stereotype.Repository`): Marks a persistence bean (`UserRepository`, `TaskRepository`).
- `@Component` (`org.springframework.stereotype.Component`): Generic Spring-managed bean (`UserMapper`, `TaskMapper`).
- `HttpStatus` (`org.springframework.http.HttpStatus`): Enum of HTTP status codes (`CREATED` = 201, `NO_CONTENT` = 204, `NOT_FOUND` = 404, `CONFLICT` = 409).
- `ResponseEntity<T>` (`org.springframework.http.ResponseEntity`): Represents a full HTTP response (status code + headers + body), used in `GlobalExceptionHandler` to set dynamic error status codes.
- `Logger` / `LoggerFactory` (`org.slf4j.*`): SLF4J logging facade used in `TaskService` (`log.info(...)`) and `GlobalExceptionHandler` (`log.error(..., ex)`).

### Spring Web MVC (`org.springframework.web.*`)
- `@RestController` (`@Controller` + `@ResponseBody`): Marks a web controller whose return values are automatically serialized to JSON (not HTML templates).
- `@RequestMapping("/api/...")`: Sets the base URL path for all handler methods in a controller.
- `@GetMapping`, `@PostMapping`, `@PutMapping`, `@DeleteMapping`: Map HTTP `GET`, `POST`, `PUT`, `DELETE` requests (with optional sub-paths like `"/{id}"`) to Java methods.
- `@PathVariable`: Extracts a variable segment from the URL path (e.g., `5` from `/api/users/5`).
- `@RequestParam(required = false)`: Reads an optional URL query parameter (e.g., `status` or `userId` in `/api/tasks?status=DONE`).
- `@RequestBody`: Tells Spring MVC to deserialize the HTTP JSON body into the parameter DTO via Jackson.
- `@ResponseStatus(...)`: Overrides the default `200 OK` HTTP status on success (e.g., `201 Created`, `204 No Content`).
- `@RestControllerAdvice`: Global interceptor across all `@RestController`s whose `@ExceptionHandler` methods return JSON.
- `@ExceptionHandler(...)`: Routes a specific thrown exception type to a custom handler method.
- `ErrorResponse` (`org.springframework.web.ErrorResponse`): Interface implemented by Spring MVC HTTP exceptions (`404` unknown route, `405` wrong HTTP method, `415` wrong `Content-Type`).
- `MethodArgumentNotValidException`: Thrown when `@Valid` fails on a `@RequestBody` DTO.
- `HttpMessageNotReadableException`: Thrown when the body is missing, invalid JSON, or contains an invalid enum value.
- `MethodArgumentTypeMismatchException`: Thrown when a path or query parameter cannot be converted to its target Java type (`Long` or `TaskStatus`).

### Jakarta Bean Validation (`jakarta.validation.*`)
- `@Valid`: Triggers recursive constraint validation on the annotated parameter before the controller method runs.
- `@NotBlank`: Rejects `null`, `""`, and whitespace-only strings (`"   "`).
- `@NotNull`: Rejects `null` (works on non-Strings like `Long userId` or `TaskStatus status`).
- `@Size(max = N)`: Validates maximum character length of a string (ignores `null`).
- `@Email`: Validates email address format (ignores `null`).
- `@Pattern(regexp = ...)`: Validates a string matches the regular expression (`^(?=.*\p{L}).+$` checks for at least one Unicode letter `\p{L}`).

### Jackson 3 (`tools.jackson.*`)
*(Spring Boot 4 uses Jackson 3 under `tools.jackson.*` rather than Jackson 2's `com.fasterxml.jackson.*`.)*
- `JsonMapper` (`tools.jackson.databind.json.JsonMapper`): Thread-safe JSON parser/writer built with `JsonMapper.builder().build()` in repositories to read/write `data/*.json`.
- `TypeReference<List<T>>` (`tools.jackson.core.type.TypeReference`): Captures generic type info (`List<User>`, `List<Task>`) at runtime so Jackson knows what element type to deserialize JSON arrays into (because Java erases generic types at runtime).

### Key Java Constructs Used
- `record`: Concise immutable data carrier class (`User`, `Task`, DTOs) whose fields are accessed via `user.id()`, `request.name()`, etc.
- `synchronized`: Mutual-exclusion lock on repository methods (`findAll`, `findById`, `save`, `deleteById`, `exportJsonTo`) so concurrent HTTP threads cannot corrupt the in-memory list or JSON file.
- `Optional<T>`: Container representing a value that may or may not exist (`findById`), paired with `.orElseThrow(...)` in services.
- `LinkedHashMap`: Insertion-order map used in `GlobalExceptionHandler.handleValidation` with `errors.merge(field, msg, (a, b) -> a + "; " + b)` to join multiple validation errors on the same field cleanly.

---

## 9. How Postman & Swagger UI Fit In

- **Postman ([Task-Management-API.postman_collection.json](backend/postman/Task-Management-API.postman_collection.json)):**
  - Runs externally against `http://localhost:8080`.
  - Pre-request scripts prepare dynamic variables (`userEmail`, boundary lengths, fallbacks); Spring Boot processes each request and returns HTTP status + JSON; Test scripts (`pm.test` / `pm.expect`) assert statuses, response schemas, error messages, and clean up created data in Folder 4.
- **Swagger UI (`http://localhost:8080/swagger-ui.html` & `/v3/api-docs`):**
  - Generated automatically at startup by `springdoc-openapi-starter-webmvc-ui` (`3.2.1`) from `@RestController` mappings, DTO `record` fields, and Jakarta validation annotations (`required`, `maxLength`, `format`, `pattern`), letting you inspect and invoke every endpoint interactively in the browser.
