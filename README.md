# Task Management API

A REST API for managing **users** and their **tasks**, built with Spring Boot.
Each task belongs to one user (many tasks → one user). Data is stored in JSON files, so no database is needed to run it.

Built as **Mini Project 1** of the intern training plan.

## Contents

- [Features](#features)
- [Tech stack](#tech-stack)
- [Getting started](#getting-started)
- [Project structure](#project-structure)
- [Data model](#data-model)
- [API reference](#api-reference)
- [Validation and business rules](#validation-and-business-rules)
- [Error handling](#error-handling)
- [Example requests](#example-requests)
- [Web page](#web-page)
- [Testing](#testing)
- [Design decisions](#design-decisions)
- [Limitations and future work](#limitations-and-future-work)

## Features

- CRUD for **Users** and **Tasks**
- **Many-to-one** relationship: every task has an owner (`userId`)
- **Search** tasks by status, by user, or both
- **Validation** on every request body, with a message per field
- **Consistent error responses** for 400, 404 and 409 cases
- **File-based storage** in `data/users.json` and `data/tasks.json`; data survives restarts
- Layered design: controller → service → repository
- 26 unit tests, including service and model-validation edge cases
- A ready-to-run Postman collection for manual HTTP testing
- A small web page to try everything from the browser

## Tech stack

| | |
|---|---|
| Language | Java 27 |
| Framework | Spring Boot 4.1.2 (Spring MVC, Bean Validation) |
| Build tool | Maven |
| Storage | JSON files (Jackson) |
| Tests | JUnit 5 |
| API testing | Postman |

## Getting started

### Requirements

- Java 27
- Maven 3.6.3 or newer

### Run

```bash
mvn spring-boot:run
```

The API is available at **http://localhost:8080**.
Keep the terminal open: stopping it (Ctrl+C) stops the server.

The `data/` folder and its JSON files are created automatically the first time you add a user or task.

### Other commands

| Command | What it does |
|---|---|
| `mvn spring-boot:run` | Start the app |
| `mvn test` | Run the unit tests |
| `mvn package` | Build the jar into `target/` (runs the tests first) |
| `java -jar target/task-management-api-0.0.1-SNAPSHOT.jar` | Run the built jar |

## Project structure

```
task-management-api/
├── pom.xml
├── README.md
├── postman/
│   └── Task-Management-API.postman_collection.json
├── data/                              (created at runtime)
│   ├── users.json
│   └── tasks.json
└── src/
    ├── main/java/com/taskmanager/
    │   ├── TaskManagerApplication.java
    │   ├── controller/
    │   │   ├── UserController.java
    │   │   └── TaskController.java
    │   ├── service/
    │   │   ├── UserService.java
    │   │   └── TaskService.java
    │   ├── repository/
    │   │   ├── UserRepository.java
    │   │   └── TaskRepository.java
    │   ├── model/
    │   │   ├── User.java
    │   │   ├── Task.java
    │   │   └── TaskStatus.java
    │   └── exception/
    │       ├── checked/
    │       │   └── DataStorageException.java
    │       ├── unchecked/
    │       │   ├── ApiException.java
    │       │   ├── ConflictException.java
    │       │   └── ResourceNotFoundException.java
    │       └── GlobalExceptionHandler.java
    └── test/java/com/taskmanager/
        ├── model/
        │   └── ModelValidationTest.java
        └── service/
            ├── UserServiceTest.java
            ├── TaskServiceTest.java
            ├── FakeUserRepository.java
            └── FakeTaskRepository.java
```

### How a request flows

```
Request → Controller → Service → Repository → JSON file
          (HTTP,       (business   (storage)
          validation)   rules)
```

| Layer | Responsibility |
|---|---|
| **Controller** | Maps URLs to methods, validates the request body, returns the HTTP status |
| **Service** | Applies the rules (owner must exist, email must be unique, and so on) |
| **Repository** | The only layer that knows data is stored in files |

## Data model

### User

| Field | Type | Notes |
|---|---|---|
| `id` | number | Assigned by the server |
| `name` | string | Required |
| `email` | string | Required, valid email, unique (case-insensitive) |

### Task

| Field | Type | Notes |
|---|---|---|
| `id` | number | Assigned by the server |
| `title` | string | Required |
| `description` | string | Optional |
| `status` | string | `TODO` (default), `IN_PROGRESS` or `DONE` |
| `userId` | number | Required, must be the id of an existing user |

## API reference

Base URL: `http://localhost:8080`

### Users

| Method | URL | Description | Success |
|---|---|---|---|
| `POST` | `/api/users` | Create a user | `201` |
| `GET` | `/api/users` | List all users | `200` |
| `GET` | `/api/users/{id}` | Get one user | `200` |
| `PUT` | `/api/users/{id}` | Replace a user | `200` |
| `DELETE` | `/api/users/{id}` | Delete a user (only if they have no tasks) | `204` |

### Tasks

| Method | URL | Description | Success |
|---|---|---|---|
| `POST` | `/api/tasks` | Create a task | `201` |
| `GET` | `/api/tasks` | List tasks, optionally filtered | `200` |
| `GET` | `/api/tasks/{id}` | Get one task | `200` |
| `PUT` | `/api/tasks/{id}` | Replace a task | `200` |
| `DELETE` | `/api/tasks/{id}` | Delete a task | `204` |

### Searching tasks

`GET /api/tasks` accepts two optional query parameters, which can be combined:

| Parameter | Example | Effect |
|---|---|---|
| `status` | `/api/tasks?status=DONE` | Only tasks with that status |
| `userId` | `/api/tasks?userId=1` | Only tasks owned by that user |
| both | `/api/tasks?status=TODO&userId=1` | Tasks matching both |

Searching for a user with no tasks (or an unknown user id) returns an empty list.

> **Note on PUT:** `PUT` replaces the whole object, so send every field.
> If you leave out `status` on a task update, it is reset to `TODO`.

## Validation and business rules

### Validation (returns `400`)

| Field | Rule | Message |
|---|---|---|
| User `name` | Not blank | `name is required` |
| User `email` | Not blank | `email is required` |
| User `email` | Valid email format | `email is not valid` |
| Task `title` | Not blank | `title is required` |
| Task `userId` | Present | `userId is required` |
| Task `status` | One of `TODO`, `IN_PROGRESS`, `DONE` | rejected as a bad request |

### Business rules

| Rule | Where | Response |
|---|---|---|
| A task's owner must exist | Creating or updating a task | `404` |
| Emails are unique, ignoring case | Creating or updating a user | `409` |
| A user who still has tasks can't be deleted | Deleting a user | `409` |
| Unknown user or task id | Get, update, delete | `404` |

Because there is no database, these rules play the role of foreign-key and unique constraints, and the service layer enforces them.

## Error handling

The project separates **unchecked exceptions** from **checked exceptions**.

### Exception hierarchy

| Class | Package | Type | Status | When it occurs |
|---|---|---|---:|---|
| `ApiException` | `com.taskmanager.exception.unchecked` | Unchecked (`RuntimeException`) | Configurable | Base class for application/business-rule errors |
| `ConflictException` | `com.taskmanager.exception.unchecked` | Unchecked | `409 Conflict` | Duplicate email or deleting a user who still has tasks |
| `ResourceNotFoundException` | `com.taskmanager.exception.unchecked` | Unchecked | `404 Not Found` | A missing user, task, or task owner |
| `DataStorageException` | `com.taskmanager.exception.checked` | Checked (`Exception`) | `500 Internal Server Error` | A file export/storage operation fails |

### `ApiException`

`ApiException` is the base unchecked exception for API/business-rule failures. It stores an HTTP `HttpStatus`, provides `getStatus()`, and allows handlers or tests to read the intended status. It extends `RuntimeException`, so callers do not need `throws` declarations or try/catch blocks.

### `ConflictException`

`ConflictException` extends `ApiException` and always uses HTTP `409 Conflict`. It is thrown when:

- a create or update uses an email already assigned to another user
- a user is deleted while tasks still reference that user

### `ResourceNotFoundException`

`ResourceNotFoundException` extends `ApiException` and always uses HTTP `404 Not Found`. Its message has the form `<resource> <id> not found`, such as `User 99 not found` or `Task 42 not found`. It is used for unknown users/tasks and missing task owners.

### `DataStorageException`

`DataStorageException` extends `Exception`, making it a checked exception. Methods that throw it must declare `throws DataStorageException` or catch it. `TaskRepository.exportJsonTo(...)` wraps an underlying `IOException` in this exception and provides a meaningful export failure message.

Checked exceptions require explicit handling of recoverable failures. Unchecked exceptions represent application-rule failures that do not require every layer to declare or catch them.

### `GlobalExceptionHandler`

`GlobalExceptionHandler` uses `@RestControllerAdvice` to translate exceptions into JSON responses:

- `handleApi(ApiException)` handles the unchecked business-rule hierarchy
- `handleValidation(MethodArgumentNotValidException)` handles Bean Validation errors and combines multiple messages for a field
- `handleUnreadable(HttpMessageNotReadableException)` handles malformed/missing JSON and invalid enum values
- `handleTypeMismatch(MethodArgumentTypeMismatchException)` handles invalid query/path values
- `handleDataStorage(DataStorageException)` handles checked storage/export failures as HTTP `500`
- `handleOther(Exception)` handles unexpected failures as HTTP `500`

## Example requests

```bash
# create a user
curl -X POST localhost:8080/api/users \
  -H "Content-Type: application/json" \
  -d '{"name":"Mayur","email":"mayur@example.com"}'

# create a task for user 1 (status defaults to TODO)
curl -X POST localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d '{"title":"Write README","description":"Document the endpoints","userId":1}'

# list all tasks
curl localhost:8080/api/tasks

# search: tasks that are TODO and belong to user 1
curl "localhost:8080/api/tasks?status=TODO&userId=1"

# update a task (PUT replaces the whole task)
curl -X PUT localhost:8080/api/tasks/1 \
  -H "Content-Type: application/json" \
  -d '{"title":"Write README","description":"Done","status":"DONE","userId":1}'

# delete a task
curl -X DELETE localhost:8080/api/tasks/1

# see a validation error (blank title, no owner)
curl -X POST localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d '{"title":""}'
```

### Postman

Import `postman/Task-Management-API.postman_collection.json` into Postman and run the collection with the **Collection Runner**.

- 32 requests in four folders: Users, Tasks, Error cases, Cleanup
- Ids are passed between requests automatically
- Each request has checks for the expected status code
- The *Error cases* folder contains requests that are meant to fail, to show validation and error handling
- The base URL is the `baseUrl` collection variable (`http://localhost:8080`)

Start the application before running it.

## Web page

With the app running, open **http://localhost:8080/** for a simple page to try out the API:

- add and delete users
- add tasks and assign an owner
- change a task's status or owner
- filter tasks by status and user
- see every request and response (including errors) in a log at the bottom

The page lives in `src/main/resources/static/index.html`. Spring Boot serves it automatically.

## Testing

```bash
mvn test
```

26 JUnit 5 unit tests cover service behavior and model validation.

| Test class | Tests | Covers |
|---|---:|---|
| `UserServiceTest` | 9 | Create/get/update/delete, duplicate email, missing users, task constraints, and edge cases |
| `TaskServiceTest` | 11 | Default status, missing owners/tasks, search combinations, reassignment, update, and delete cases |
| `ModelValidationTest` | 6 | Blank/null fields, invalid email/status, maximum lengths, and boundary-valid values |

The tests use in-memory fake repositories (`FakeUserRepository`, `FakeTaskRepository`), so they never touch the real `data/` files and don't need Spring to start.

Per-test results are in `target/surefire-reports/` after a run.

## Design decisions

**Layered architecture.** Controllers only deal with HTTP, services hold the rules, and repositories only handle storage. This keeps each class small and makes the storage replaceable.

**Constructor injection.** Every class receives its dependencies through its constructor, and the fields are `final`. An object can't exist without what it needs, and tests can build services by hand with fake repositories.

**Avoiding a circular dependency.** `TaskService` depends on `UserService` (to check that an owner exists). `UserService` therefore depends on `TaskRepository`, not `TaskService`, to check whether a user still has tasks. If both services depended on each other, Spring couldn't create either of them.

**Checked and unchecked exceptions.** `ApiException`, `ConflictException`, and `ResourceNotFoundException` form the unchecked hierarchy used for REST/business-rule failures. `DataStorageException` is checked and represents recoverable file/export failures. `GlobalExceptionHandler` centralizes JSON response conversion for both exception families and framework validation/parsing exceptions.

**File storage behind the repositories.** Data is loaded from and written directly to the JSON files by the repository classes. Controllers and services do not perform file operations, so storage can later be replaced by a database with minimal changes to the rest of the application.

**Models double as request bodies.** `User` and `Task` are Java records that carry the validation annotations and are used directly in the API. This keeps the project small. A larger project would add separate request and response classes.

## Limitations and future work

- **No database.** Planned: PostgreSQL/MySQL with Spring Data JPA, using `@ManyToOne` for the user–task relationship and real foreign-key constraints.
- **Whole-file rewrites.** Every change rewrites the entire JSON file. Fine for a small project, but not for large data.
- **Single instance only.** The data is held in memory, so running two copies of the app against the same files would conflict.
- **No authentication.** Anyone who can reach the API can read and change any data.
- **No pagination** on list endpoints.
- **Error format.** Errors raised by Spring itself (malformed JSON, unknown URL) don't use the custom error shape.
- **Only the service layer is unit-tested.** Controller-level tests could be added.