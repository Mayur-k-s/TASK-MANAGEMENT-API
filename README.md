# Task Management API

Simple Spring Boot REST API with **User** and **Task** (many tasks -> one user).
Data is saved in JSON files (`data/users.json`, `data/tasks.json`), no database.

**Needs:** Java 27, Maven. **Run:** `mvn spring-boot:run` (http://localhost:8080)

## Structure
`controller` (HTTP) -> `service` (rules) -> `repository` (reads/writes the JSON files)

## Endpoints

| Method | URL | What it does | Success |
|---|---|---|---|
| POST | `/api/users` | create user | 201 |
| GET | `/api/users` | list users | 200 |
| GET | `/api/users/{id}` | get one user | 200 |
| PUT | `/api/users/{id}` | update user | 200 |
| DELETE | `/api/users/{id}` | delete user (409 if they have tasks) | 204 |
| POST | `/api/tasks` | create task | 201 |
| GET | `/api/tasks` | list tasks; filter with `?status=DONE&userId=1` | 200 |
| GET | `/api/tasks/{id}` | get one task | 200 |
| PUT | `/api/tasks/{id}` | update task | 200 |
| DELETE | `/api/tasks/{id}` | delete task | 204 |

Status values: `TODO` (default), `IN_PROGRESS`, `DONE`.

## Errors
| Code | When |
|---|---|
| 400 | missing/invalid fields, bad status value |
| 404 | user or task doesn't exist (also when a task's `userId` is unknown) |
| 409 | email already used; deleting a user who still has tasks |

Example 400: `{"status":400,"message":"Validation failed","errors":{"title":"title is required"}}`

## Try it
```bash
curl -X POST localhost:8080/api/users -H "Content-Type: application/json" \
  -d '{"name":"Mayur","email":"mayur@example.com"}'

curl -X POST localhost:8080/api/tasks -H "Content-Type: application/json" \
  -d '{"title":"Write README","description":"Document endpoints","userId":1}'

curl "localhost:8080/api/tasks?status=TODO&userId=1"

curl -X PUT localhost:8080/api/tasks/1 -H "Content-Type: application/json" \
  -d '{"title":"Write README","description":"Done","status":"DONE","userId":1}'
```
