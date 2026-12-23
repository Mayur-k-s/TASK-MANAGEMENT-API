# SOLID Principles Audit — `task-management-api`

## 1. Architecture Summary

This is a Java 21 / Spring Boot 4.1.2 REST API (`com.taskmanager`) for managing users and tasks backed by MySQL via Spring Data JPA and Hibernate (`backend/pom.xml`, 36 files / 1,370 LOC in `backend/src/main/java`).
It follows a clean 3-tier layout (`Controller -> Service -> Repository`) with separate Bean-Validated request/response records (`dto/request`, `dto/response`) and stateless `@Component` mappers (`mapper/`).
`Task` owns domain behavior (`isOverdue`, `effectivePriority`) alongside `TaskPriority` / `TaskStatus` defaults, while `TaskRepositoryCustom` (`TaskRepositoryImpl` + `TaskSpecifications`) isolates JPA Criteria queries behind `TaskRepository`.
`UserService` depends only on the narrow `TaskOwnershipQuery` slice, and `TaskSort` stays web-agnostic while `GlobalExceptionHandler` handles `ApiException` subclasses and `@EnumLabel`-annotated enums polymorphically.
An injectable `Clock` bean on `TaskManagerApplication` keeps time-based due-date validation and overdue calculation deterministic.

**File Inventory by Layer (36 files):**
- **Controller (2):** `TaskController.java`, `UserController.java`
- **Service (2):** `TaskService.java`, `UserService.java`
- **Repository (6):** `TaskOwnershipQuery.java`, `TaskRepository.java`, `TaskRepositoryCustom.java`, `TaskRepositoryImpl.java`, `TaskSpecifications.java`, `UserRepository.java`
- **Entity / Model (6):** `EnumLabel.java`, `Task.java`, `TaskPriority.java`, `TaskSort.java`, `TaskStatus.java`, `User.java`
- **DTO — Request (7):** `CreateTaskRequest.java`, `PatchRequest.java`, `PatchTaskRequest.java`, `UpdateTaskRequest.java`, `CreateUserRequest.java`, `PatchUserRequest.java`, `UpdateUserRequest.java`
- **DTO — Response (4):** `CreateTaskResponse.java`, `TaskResponse.java`, `CreateUserResponse.java`, `UserResponse.java`
- **Mapper (2):** `TaskMapper.java`, `UserMapper.java`
- **Exception (6):** `GlobalExceptionHandler.java`, `ApiException.java`, `BadRequestException.java`, `EmailConflictException.java`, `ResourceNotFoundException.java`, `UserTaskConflictException.java`
- **Config (0):** *(none in a dedicated `config/` package; `Clock` bean lives on `TaskManagerApplication.java`)*
- **Other (1):** `TaskManagerApplication.java`

---

## 2. Scorecard Table

| File | Layer | S | O | L | I | D | Note |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `TaskController.java` | Controller | Pass | Pass | Pass | Pass | Pass | Thin HTTP adapter; concrete `TaskService` injection is practical at this size. |
| `UserController.java` | Controller | Pass | Pass | Pass | Pass | Pass | Thin HTTP adapter; concrete `UserService` injection is practical at this size. |
| `TaskService.java` | Service | Warn | Pass | Pass | Pass | Pass | Clean service boundary; retains `validateDueDateNotPast` and direct `UserRepository` lookup. |
| `UserService.java` | Service | Pass | Pass | Pass | Pass | Pass | Focused service using `TaskOwnershipQuery` ISP slice; no circular service dependencies. |
| `TaskOwnershipQuery.java` | Repository | Pass | Pass | Pass | Pass | Pass | Minimal 1-method interface isolating user task-existence checks. |
| `TaskRepository.java` | Repository | Pass | Pass | Pass | Pass | Pass | Clean Spring Data repository combining JPA, custom search, and ownership slice. |
| `TaskRepositoryCustom.java` | Repository | Pass | Pass | Pass | Pass | Pass | Focused domain search contract hiding JPA Criteria from `TaskService`. |
| `TaskRepositoryImpl.java` | Repository | Pass | Pass | Pass | Pass | Warn | Executes criteria queries cleanly; instantiates `new TaskSpecifications()` for `@DataJpaTest` support. |
| `TaskSpecifications.java` | Repository | Warn | Warn | Pass | Pass | Pass | Re-expresses `Task.isOverdue` in SQL; sort/filter builders require edits when new variants arrive. |
| `UserRepository.java` | Repository | Pass | Pass | Pass | Pass | Pass | Minimal repository interface with a single case-insensitive email lookup. |
| `EnumLabel.java` | Entity / Model | Pass | Pass | Pass | Pass | Pass | Lightweight runtime metadata annotation for API enum validation nouns. |
| `Task.java` | Entity / Model | Pass | Pass | Pass | Pass | Pass | Cohesive JPA entity owning `effectivePriority()` and `isOverdue(LocalDate)`. |
| `TaskPriority.java` | Entity / Model | Pass | Pass | Pass | Pass | Pass | Domain enum carrying `sortRank()`, `orDefault(...)`, and `@EnumLabel`. |
| `TaskSort.java` | Entity / Model | Pass | Pass | Pass | Pass | Pass | Pure sort enum throwing standard `IllegalArgumentException` with no HTTP imports. |
| `TaskStatus.java` | Entity / Model | Pass | Pass | Pass | Pass | Pass | Workflow enum carrying `orDefault(...)` and `@EnumLabel`. |
| `User.java` | Entity / Model | Pass | Pass | Pass | Pass | Pass | Clean JPA entity matching persistence schema constraints. |
| `CreateTaskRequest.java` | DTO (Request) | Pass | Pass | Pass | Pass | Pass | Immutable creation DTO with Bean Validation annotations. |
| `PatchRequest.java` | DTO (Request) | Pass | Pass | Warn | Pass | Pass | Reflective `changedFields()` removes duplication; implicitly assumes implementers are Java records. |
| `PatchTaskRequest.java` | DTO (Request) | Pass | Pass | Pass | Pass | Pass | Pure partial-update record delegating field inspection to `PatchRequest`. |
| `UpdateTaskRequest.java` | DTO (Request) | Pass | Pass | Pass | Pass | Pass | Immutable PUT replacement DTO with required `status` and `userId`. |
| `CreateUserRequest.java` | DTO (Request) | Pass | Pass | Pass | Pass | Pass | Immutable creation DTO with strict name and email validation. |
| `PatchUserRequest.java` | DTO (Request) | Pass | Pass | Pass | Pass | Pass | Pure partial-update record delegating field inspection to `PatchRequest`. |
| `UpdateUserRequest.java` | DTO (Request) | Pass | Pass | Pass | Pass | Pass | Immutable PUT replacement DTO. |
| `CreateTaskResponse.java` | DTO (Response) | Pass | Pass | Pass | Pass | Pass | Pure immutable response record with zero entity dependencies. |
| `TaskResponse.java` | DTO (Response) | Pass | Pass | Pass | Pass | Pass | Pure immutable response record with zero entity dependencies. |
| `CreateUserResponse.java` | DTO (Response) | Pass | Pass | Pass | Pass | Pass | Pure immutable response record with zero entity dependencies. |
| `UserResponse.java` | DTO (Response) | Pass | Pass | Pass | Pass | Pass | Pure immutable response record with zero entity dependencies. |
| `TaskMapper.java` | Mapper | Pass | Pass | Pass | Pass | Pass | Pure, `Clock`-free mapper delegating domain defaults and overdue checks to `model`. |
| `UserMapper.java` | Mapper | Pass | Pass | Pass | Pass | Pass | Clean mapper; keeping `.trim()` here intentionally preserves pre-trim `@Size(max=100)` validation. |
| `GlobalExceptionHandler.java` | Exception | Pass | Warn | Pass | Pass | Warn | Enum errors are open via `@EnumLabel`; retains `LocalDate` check and Jackson `InvalidFormatException`. |
| `ApiException.java` | Exception | Pass | Pass | Pass | Pass | Pass | Clean runtime exception base carrying `HttpStatus` and message. |
| `BadRequestException.java` | Exception | Pass | Pass | Pass | Pass | Pass | Clean HTTP 400 domain exception. |
| `EmailConflictException.java` | Exception | Pass | Pass | Pass | Pass | Pass | Clean HTTP 409 conflict exception. |
| `ResourceNotFoundException.java` | Exception | Pass | Pass | Pass | Pass | Pass | Clean HTTP 404 lookup exception. |
| `UserTaskConflictException.java` | Exception | Pass | Pass | Pass | Pass | Pass | Clean HTTP 409 delete-guard exception. |
| `TaskManagerApplication.java` | Other | Pass | Pass | Pass | Pass | Pass | Bootstraps Spring Boot and registers `Clock` bean cleanly for a small app. |

---

## 3. Findings (Files with `Warn` or `Fail`)

### `TaskSpecifications.java`

1. **Duplicate SQL overdue business rule (`S`)**
   - **Principle violated:** S — Single Responsibility
   - **Severity:** Medium
   - **Evidence:** `backend/src/main/java/com/taskmanager/repository/TaskSpecifications.java:82-94`
     ```java
     if (overdue != null) {
         // Mirrors Task.isOverdue(today) at the SQL level.
         if (overdue) {
             predicates.add(cb.isNotNull(root.get(FIELD_DUE_DATE)));
             predicates.add(cb.lessThan(root.get(FIELD_DUE_DATE), today));
             predicates.add(cb.notEqual(root.get(FIELD_STATUS), TaskStatus.DONE));
         } ...
     }
     ```
   - **Why it is a problem in this project:** While unavoidable for database-side filtering in SQL without stored/computed columns, the business definition of "overdue" exists both in Java (`Task.isOverdue(LocalDate)`, `Task.java:122-124`) and in JPA Criteria (`TaskSpecifications.java:84-93`), so changing overdue semantics requires updating both.
   - **Suggested fix:** Add a `@Formula` / database generated column if Hibernate-level querying becomes complex, or keep the explicit cross-reference comment tested in `@DataJpaTest` + integration tests.

2. **Closed sort/filter wiring requires editing `TaskSpecifications` for new variants (`O`)**
   - **Principle violated:** O — Open/Closed
   - **Severity:** Low
   - **Evidence:** `backend/src/main/java/com/taskmanager/repository/TaskSpecifications.java:35-39, 64-96`
     ```java
     public TaskSpecifications() {
         this(Map.of(
                 TaskSort.PRIORITY, TaskSpecifications::orderByPriority,
                 TaskSort.DUE_DATE, TaskSpecifications::orderByDueDate));
     }
     ```
   - **Why it is a problem in this project:** The `EnumSet.allOf(TaskSort.class)` constructor check (`lines 42-44`) prevents silent runtime `NullPointerException`s if a new `TaskSort` enum constant is added, which is good. However, registering new sort strategies or new query filter fields still requires modifying `TaskSpecifications`. *(Acceptable at this project's 2-sort / 4-filter scale.)*
   - **Suggested fix:** Move order-expression construction onto strategy classes or `TaskSortOrder` helpers if more than 3–4 sort modes are added later.

---

### `TaskRepositoryImpl.java`

1. **Direct `new TaskSpecifications()` instantiation instead of abstraction injection (`D`)**
   - **Principle violated:** D — Dependency Inversion
   - **Severity:** Low
   - **Evidence:** `backend/src/main/java/com/taskmanager/repository/TaskRepositoryImpl.java:21-22`
     ```java
     private final EntityManager em;
     private final TaskSpecifications specifications = new TaskSpecifications();
     ```
   - **Why it is a problem in this project:** Creating `TaskSpecifications` with `new` prevents injecting a mock/alternative query builder into `TaskRepositoryImpl`. Note why this is a pragmatic and acceptable tradeoff here: Spring Data `@DataJpaTest` slices do not scan `@Component` helpers, so requiring constructor injection of a `@Component TaskSpecifications` broke unrelated `@DataJpaTest` contexts (such as `UserRepositoryDataJpaTest`), whereas `TaskService` unit tests already mock the higher-level `TaskRepository` interface directly.
   - **Suggested fix:** Only inject a bean if `TaskSpecifications` ever acquires external dependencies (e.g., an auditing/security context), and register it via a shared JPA test slice configuration.

---

### `TaskService.java`

1. **Service retains due-date validation helper and direct `UserRepository` lookup (`S`)**
   - **Principle violated:** S — Single Responsibility
   - **Severity:** Low
   - **Evidence:** `backend/src/main/java/com/taskmanager/service/TaskService.java:32, 113-128`
     ```java
     private User findUser(Long userId) {
         return users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
     }

     private void validateDueDateNotPast(LocalDate dueDate, LocalDate existingDueDate, LocalDate today) { ... }
     ```
   - **Why it is a problem in this project:** `TaskService` validates scheduling rules (`validateDueDateNotPast`) and duplicates user lookup (`UserService.find`, `UserService.java:87-89`) directly against `UserRepository`. At 129 lines, this is completely reasonable for a small CRUD API and avoids circular `TaskService <-> UserService` coupling. *(Also note `TaskSort.fromQueryParam` at line 53 is a static call on an enum, which is easily testable since `TaskSort` is pure.)*
   - **Suggested fix:** Extract a small `UserLookup` helper/service or move `validateDueDateNotPast` into `Task` domain methods if task scheduling rules grow significantly.

---

### `PatchRequest.java`

1. **Implicit `record`-only contract in default `changedFields()` (`L`)**
   - **Principle violated:** L — Liskov Substitution
   - **Severity:** Low
   - **Evidence:** `backend/src/main/java/com/taskmanager/dto/request/PatchRequest.java:11-16`
     ```java
     default List<String> changedFields() {
         List<String> fields = new ArrayList<>();
         for (RecordComponent component : getClass().getRecordComponents()) { ... }
     ```
   - **Why it is a problem in this project:** `Class.getRecordComponents()` returns `null` on non-record classes. If a future non-record class implements `PatchRequest` without overriding `changedFields()`, calling `changedFields()` throws a `NullPointerException`. *(Today both implementers — `PatchTaskRequest` and `PatchUserRequest` — are `record` types, so runtime behavior is safe.)*
   - **Suggested fix:** Seal `PatchRequest` to explicitly list its record implementers (`public sealed interface PatchRequest permits PatchTaskRequest, PatchUserRequest`) or handle `components == null`:
     ```java
     // Before: open interface assumes every implementer is a Java record
     public interface PatchRequest { ... }

     // After: compiler guarantees only known records implement PatchRequest
     public sealed interface PatchRequest permits PatchTaskRequest, PatchUserRequest { ... }
     ```

---

### `GlobalExceptionHandler.java`

1. **Special-case `LocalDate` check and direct Jackson `InvalidFormatException` coupling (`O`, `D`)**
   - **Principle violated:** O — Open/Closed, D — Dependency Inversion
   - **Severity:** Low
   - **Evidence:** `backend/src/main/java/com/taskmanager/exception/GlobalExceptionHandler.java:22, 49-63`
     ```java
     import tools.jackson.databind.exc.InvalidFormatException;
     ...
     if (ex.getCause() instanceof InvalidFormatException ife) {
         Class<?> targetType = ife.getTargetType();
         if (targetType == LocalDate.class) { ... }
         if (targetType != null && targetType.isEnum()) { ... }
     }
     ```
   - **Why it is a problem in this project:** While enums are now completely open via `targetType.isEnum()` + `@EnumLabel`, handling custom scalar formats (`LocalDate.class` and `DateTimeException`) uses explicit `if` checks and ties the handler to Jackson 3's `InvalidFormatException`. Practically minor for a single date type in Spring MVC.
   - **Suggested fix:** Keep a small `Map<Class<?>, String>` for custom format hints if additional scalar types (`LocalDateTime`, `UUID`) are added later.

---

## 4. What Is Done Well

1. **Strong Separation of Concerns Across All Layers:** Controllers only route HTTP calls and validate DTOs; `TaskService` has zero knowledge of JPA `Specification` thanks to `TaskRepositoryCustom` / `TaskRepositoryImpl`; response DTOs have zero `@Entity` imports; and `Task` / `TaskPriority` / `TaskStatus` own their domain defaults and `isOverdue` rules.
2. **True Interface Segregation (`TaskOwnershipQuery` & Verb-Specific Request DTOs):** `UserService` depends solely on `TaskOwnershipQuery.existsByUserId(Long)` rather than full `TaskRepository`, and separate `Create*`, `Update*`, and `Patch*` records enforce exact per-endpoint validation rules cleanly.
3. **Clean Polymorphism & Open/Closed Extensibility:** `ApiException` subclasses handle all custom 400/404/409 statuses via one `handleApi` method; `GlobalExceptionHandler` handles any enum generically via `@EnumLabel` + `isEnum()`; `TaskPriority.sortRank()` drives `TaskSpecifications` dynamically; and `PatchRequest.changedFields()` handles any PATCH record components automatically.
4. **High Unit-Testability via Constructor Injection & `Clock`:** Zero `@Autowired` fields anywhere, pure value-parsing `TaskSort`, mockable `TaskRepository.findByFilters(...)` and `TaskOwnershipQuery`, and an injected `@Bean Clock` let unit, slice, and integration tests verify all behavior cleanly.

---

## 5. Top 5 Refactors in Priority Order

*(All remaining items are optional at the current project size and require minimal change.)*

1. **Seal `PatchRequest` (`permits PatchTaskRequest, PatchUserRequest`)** — *Small effort* — Enforces at compile time that only Java `record` types implement `PatchRequest`, eliminating any `getRecordComponents() == null` `NullPointerException` risk.
2. **Make `TaskSpecifications` sort/filter registration pluggable if query complexity grows** — *Medium effort* — Splits each sort/filter concern into strategy beans if `Task` grows beyond 2 sorts or 4 filters.
3. **Replace `LocalDate` / `DateTimeException` branches in `GlobalExceptionHandler.handleUnreadable` with a type-hint map** — *Small effort* — Allows future custom scalar types (`LocalDateTime`, `UUID`) to declare expected format messages without editing `handleUnreadable`.
4. **Move `TaskService.validateDueDateNotPast` / `findUser` into dedicated helpers if rules grow** — *Small effort* — Keeps `TaskService` purely focused on orchestration if scheduling rules or cross-aggregate user validation become richer.
5. **Inject `TaskSpecifications` into `TaskRepositoryImpl` (if it ever gains external dependencies)** — *Small effort* — Today `new TaskSpecifications()` is stateless and `@DataJpaTest`-friendly; only inject it if `TaskSpecifications` later needs Spring beans.

---

## 6. Overall Verdict

| Principle | Score | Reason |
| :--- | :---: | :--- |
| **S — Single Responsibility** | **9 / 10** | Every layer and class has a clear focus, with only `TaskService`'s small due-date/user helper and `TaskSpecifications`'s SQL overdue predicate spanning two concerns. |
| **O — Open/Closed** | **9 / 10** | Exceptions (`ApiException`, `@EnumLabel`), `TaskPriority.sortRank()`, and `PatchRequest` extend cleanly without edits, leaving only `TaskSpecifications` and `GlobalExceptionHandler`'s `LocalDate` check as minor closed points. |
| **L — Liskov Substitution** | **9 / 10** | `ApiException` subclasses and repository overrides uphold contracts without surprises, tempered only by `PatchRequest` implicitly assuming Java `record` implementers. |
| **I — Interface Segregation** | **10 / 10** | Verb-scoped DTOs, `TaskOwnershipQuery`, `TaskRepositoryCustom`, and focused repository interfaces ensure no class depends on unused methods. |
| **D — Dependency Inversion** | **9 / 10** | Strict constructor injection, injectable `Clock`, domain-pure `TaskSort`, and JPA `Specification` hiding behind `TaskRepositoryCustom` keep coupling healthy aside from `new TaskSpecifications()` in `TaskRepositoryImpl` and Jackson's `InvalidFormatException`. |
