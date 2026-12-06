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
- 15 unit tests and a ready-to-run Postman collection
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
├── data/                              (created at runtime, git-ignored)
│   ├── users.json
│   └── tasks.json
└── src/
    ├── main/
    │   ├── java/com/taskmanager/
    │   │   ├── TaskManagerApplication.java     starts Spring Boot
    │   │   ├── controller/
    │   │   │   ├── UserController.java         /api/users endpoints
    │   │   │   └── TaskController.java         /api/tasks endpoints
    │   │   ├── service/
    │   │   │   ├── UserService.java            user business rules
    │   │   │   └── TaskService.java            task business rules
    │   │   ├── repository/
    │   │   │   ├── UserRepository.java         reads/writes users.json
    │   │   │   └── TaskRepository.java         reads/writes tasks.json
    │   │   ├── model/
    │   │   │   ├── User.java
    │   │   │   ├── Task.java
    │   │   │   └── TaskStatus.java             TODO, IN_PROGRESS, DONE
    │   │   └── exception/
    │   │       ├── ApiException.java           error that carries an HTTP status
    │   │       └── GlobalExceptionHandler.java turns exceptions into JSON responses
    │   └── resources/
    │       ├── application.properties
    │       └── static/index.html               the web page
    └── test/java/com/taskmanager/service/
        ├── UserServiceTest.java
        ├── TaskServiceTest.java
        ├── FakeUserRepository.java             in-memory test helpers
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

All errors from the application's own rules use the same JSON shape.

**Business rule errors** (`404`, `409`):

```json
{
  "status": 404,
  "message": "User 99 not found"
}
```

**Validation errors** (`400`) list every failing field:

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

### Status codes used

| Code | Meaning | Examples |
|---|---|---|
| `200` | OK | Successful read or update |
| `201` | Created | New user or task |
| `204` | No content | Successful delete |
| `400` | Bad request | Missing field, invalid email, unknown status value, malformed JSON |
| `404` | Not found | Unknown id, task for a user that doesn't exist |
| `409` | Conflict | Duplicate email, deleting a user who still has tasks |

> Errors raised by Spring itself (for example malformed JSON or an unknown URL) use Spring's default error format instead.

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

- 24 requests in four folders: Users, Tasks, Error cases, Cleanup
- Ids are passed between requests automatically
- Each request has checks for the expected status code
- The *Error cases* folder contains requests that are meant to fail, to show validation and error handling
- The base URL is the `baseUrl` collection variable (`http://localhost:8080`)

Start the application before running it.

## Web page

With the app running, open **http://localhost:8080/** for a simple page that lets you:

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

15 unit tests cover the service layer.

| Test class | Tests | Covers |
|---|---|---|
| `UserServiceTest` | 7 | ID assignment, duplicate email (409), unknown user (404), changing email, deleting a user who has tasks (409) |
| `TaskServiceTest` | 8 | Default status, owner must exist (404), search by status/user/both, reassigning owner, delete |

The tests use in-memory fake repositories (`FakeUserRepository`, `FakeTaskRepository`), so they never touch the real `data/` files and don't need Spring to start.

Per-test results are in `target/surefire-reports/` after a run.

## Design decisions

**Layered architecture.** Controllers only deal with HTTP, services hold the rules, and repositories only handle storage. This keeps each class small and makes the storage replaceable.

**Constructor injection.** Every class receives its dependencies through its constructor, and the fields are `final`. An object can't exist without what it needs, and tests can build services by hand with fake repositories.

**Avoiding a circular dependency.** `TaskService` depends on `UserService` (to check that an owner exists). `UserService` therefore depends on `TaskRepository`, not `TaskService`, to check whether a user still has tasks. If both services depended on each other, Spring couldn't create either of them.

**One custom exception.** `ApiException` carries an HTTP status and a message. A single `@RestControllerAdvice` class turns it into the JSON response, so controllers and services need no try/catch. It is unchecked (`RuntimeException`), so it passes through every layer without `throws` declarations.

**File storage behind the repositories.** Data is kept in memory and written to a JSON file after every change. A write goes to a temporary file first and is then moved into place, so a crash can't leave a half-written file. Because only the two repository classes know about files, moving to PostgreSQL or MySQL later means replacing those two classes. Controllers and services stay the same.

**Models double as request bodies.** `User` and `Task` are Java records that carry the validation annotations and are used directly in the API. This keeps the project small. A larger project would add separate request and response classes.

## Limitations and future work

- **No database.** Planned: PostgreSQL/MySQL with Spring Data JPA, using `@ManyToOne` for the user–task relationship and real foreign-key constraints.
- **Whole-file rewrites.** Every change rewrites the entire JSON file. Fine for a small project, but not for large data.
- **Single instance only.** The data is held in memory, so running two copies of the app against the same files would conflict.
- **No authentication.** Anyone who can reach the API can read and change any data.
- **No pagination** on list endpoints.
- **Error format.** Errors raised by Spring itself (malformed JSON, unknown URL) don't use the custom error shape.
- **Only the service layer is unit-tested.** Controller-level tests could be added.