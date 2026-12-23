# Design Patterns in Task Management API

## Architecture Summary

HTTP requests enter stateless REST controllers that validate DTOs, delegate transactions and business rules to services, convert data through mappers, and query MySQL via Spring Data JPA repositories.
Controllers never touch JPA entities or repositories directly, while Hibernate Criteria predicates and sort orders stay encapsulated inside `com.taskmanager.repository`.
All collaborator and `Clock` dependencies use constructor injection, forming an acyclic dependency graph suited for isolated Mockito unit tests and Spring slice tests.

```text
HTTP -> Controller (@Valid DTO) -> Service (@Transactional) -> Mapper (DTO <-> Entity) -> Repository (JPA / Criteria) -> MySQL
```

## Pattern Overview

| Pattern | Where in the Code | Problem Solved in This Project |
|---|---|---|
| Layered architecture | `controller/*`, `service/*`, `mapper/*`, `repository/*` | Separates HTTP routing, business rules, DTO mapping, and SQL persistence |
| Repository | `UserRepository`, `TaskRepository`, `TaskRepositoryCustom`, `TaskRepositoryImpl`, `TaskOwnershipQuery` | Keeps JPA/Criteria queries behind interfaces with N+1 `JOIN FETCH` control |
| DTO + Mapper | `dto/request/*`, `dto/response/*`, `UserMapper`, `TaskMapper` | Shields API JSON contracts from JPA entities and centralizes normalization/defaults |
| Dependency Injection | Constructors in `*Controller`, `*Service`, `UserLookup`, `TaskRepositoryImpl`, `TaskManagerApplication` | Eliminates field/setter injection, avoids cycles, and enables mock + fixed-`Clock` testing |
| Strategy | `TaskSortStrategy`, `PriorityTaskSortStrategy`, `DueDateTaskSortStrategy`, `TaskRepositoryImpl` | Adds new `TaskSort` orderings via new beans without editing services or query switches |
| Specification | `TaskSpecifications.withFilters`, invoked in `TaskRepositoryImpl.findByFilters` | Composes optional `status`, `userId`, `priority`, and `overdue` predicates cleanly |

## Pattern Details

### 1. Layered Architecture
`TaskController` (`backend/src/main/java/com/taskmanager/controller/TaskController.java:50-54`) only delegates DTOs to `TaskService`, which coordinates `TaskMapper` and `TaskRepository`:
```java
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse create(@Valid @RequestBody CreateTaskRequest request) {
        return taskService.create(request);
    }
```
Without strict layering, `@Valid` HTTP handling, transaction boundaries, and JPA queries would mix inside controllers and resist isolated testing.

### 2. Repository
Services depend only on interfaces such as `TaskRepository` (`backend/src/main/java/com/taskmanager/repository/TaskRepository.java:8-11`), keeping Criteria API details inside `TaskRepositoryImpl`:
```java
public interface TaskRepository extends
        JpaRepository<Task, Long>,
        TaskRepositoryCustom,
        TaskOwnershipQuery {
```
Without repositories, services would call `EntityManager` directly, duplicating Criteria boilerplate across use cases and preventing simple interface mocking.

### 3. DTO + Mapper
Controllers exchange immutable Java records and delegate all entity conversions to `UserMapper` and `TaskMapper` (`backend/src/main/java/com/taskmanager/mapper/UserMapper.java:38-40`):
```java
    public UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail());
    }
```
Without DTOs and mappers, JPA entities and lazy proxies would leak into JSON responses and field normalization/defaults would duplicate across layers.

### 4. Dependency Injection
Every controller, service, and repository helper receives its collaborators through constructors (`backend/src/main/java/com/taskmanager/service/UserLookup.java:14-16`):
```java
    public UserLookup(UserRepository users) {
        this.users = users;
    }
```
Without constructor injection, components would instantiate `new` dependencies or use field injection, hiding required collaborators and complicating fixed-`Clock` and Mockito tests.

### 5. Strategy
`TaskSortStrategy` implementations are discovered via Spring DI and registered with a startup enum check in `TaskRepositoryImpl` (`backend/src/main/java/com/taskmanager/repository/TaskRepositoryImpl.java:39-42`), following earlier cleanup that moved sorting out of `TaskSpecifications`:
```java
        if (!bySort.keySet().containsAll(EnumSet.allOf(TaskSort.class))) {
            throw new IllegalStateException("Missing sort strategy for one or more TaskSort values");
        }
        this.sortStrategies = Map.copyOf(bySort);
```
Without Strategy, adding a `TaskSort` option would force editing conditional `if`/`switch` blocks in query builders or services instead of adding one enum value and bean.

### 6. Specification
`TaskSpecifications.buildPredicates` (`backend/src/main/java/com/taskmanager/repository/TaskSpecifications.java:46-51`) appends each optional JPA Criteria predicate only when its filter argument is non-null:
```java
        List<Predicate> predicates = new ArrayList<>();
        addIfPresent(predicates, status, () -> cb.equal(root.get(FIELD_STATUS), status));
        addIfPresent(predicates, userId, () -> cb.equal(root.get(FIELD_USER).get(FIELD_ID), userId));
        addIfPresent(predicates, priority, () -> cb.equal(root.get(FIELD_PRIORITY), priority));
        addIfPresent(predicates, overdue, () -> overduePredicate(root, cb, overdue, today));
        return predicates;
```
Without Specification, optional query combinations (`status`, `userId`, `priority`, `overdue`) would require combinatorial repository methods or fragile hand-built SQL strings.

## Patterns Deliberately Not Used

- **Builder:** `Task` and DTO records hold only 2 to 8 fields populated in one constructor or mapper call, so builders add boilerplate without solving telescoping constructors.
- **Factory:** Mappers instantiate a single fixed entity or DTO type per operation with no polymorphic product families to select at runtime.
- **State:** `TaskStatus` allows free transitions (`TODO`, `IN_PROGRESS`, `DONE`) with only enum constants and `Task.isOverdue`, making per-state behavior classes unnecessary.
- **Observer:** Writes only persist state and log synchronously via SLF4J, so domain event publishers and listeners would add indirection without multiple subscribers.
