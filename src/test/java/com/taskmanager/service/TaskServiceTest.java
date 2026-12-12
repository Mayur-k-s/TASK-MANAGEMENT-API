package com.taskmanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.request.PatchTaskRequest;
import com.taskmanager.dto.request.UpdateTaskRequest;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.mapper.TaskMapper;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskSort;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.testsupport.TestFixtures;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskService unit behavior")
class TaskServiceTest {

    @Mock
    private TaskRepository tasks;

    @Mock
    private UserLookup userLookup;

    @Mock
    private TaskMapper mapper;

    @Mock
    private TaskDueDateValidator dueDateValidator;

    private Clock clock;
    private TaskService service;
    private User alice;
    private Task sampleTask;

    @BeforeEach
    void setUp() {
        clock = TestFixtures.FIXED_CLOCK;
        service = new TaskService(tasks, userLookup, mapper, dueDateValidator, clock);
        alice = TestFixtures.userWithId(1L, "Alice", "alice@example.com");
        sampleTask = TestFixtures.taskWithId(
                10L, "Write tests", "Details", TaskStatus.TODO, alice, TestFixtures.TOMORROW, TaskPriority.MEDIUM);
    }

    static Stream<LocalDate> validCreateDueDates() {
        return Stream.of(null, TestFixtures.TODAY);
    }

    private static TaskResponse responseFor(Task task, boolean overdue) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getUser().getId(),
                task.getDueDate(),
                task.effectivePriority(),
                overdue);
    }

    @Nested
    @DisplayName("search and read")
    class SearchAndReadTests {

        @ParameterizedTest(name = "sort=\"{0}\"")
        @NullAndEmptySource
        @ValueSource(strings = {"priority", "dueDate"})
        void shouldReturnTasks_whenSearchSortValidOrOmitted(String sort) {
            List<Task> found = List.of(sampleTask);
            List<TaskResponse> expected = List.of(responseFor(sampleTask, false));
            TaskSort expectedSort = TaskSort.fromQueryParam(sort);
            when(tasks.findByFilters(
                    TaskStatus.TODO, 1L, TaskPriority.MEDIUM, false, TestFixtures.TODAY, expectedSort))
                    .thenReturn(found);
            when(mapper.toResponseList(found, TestFixtures.TODAY)).thenReturn(expected);

            List<TaskResponse> actual = service.search(TaskStatus.TODO, 1L, TaskPriority.MEDIUM, false, sort);

            assertEquals(expected, actual);
            verify(tasks).findByFilters(
                    TaskStatus.TODO, 1L, TaskPriority.MEDIUM, false, TestFixtures.TODAY, expectedSort);
        }

        @Test
        void shouldThrowBadRequest_whenSearchSortInvalid() {
            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.search(null, null, null, null, "title"));

            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals("sort must be priority or dueDate", ex.getMessage());
            verifyNoInteractions(tasks, userLookup);
        }

        @Test
        void shouldReturnTask_whenGetByIdExists() {
            TaskResponse expected = responseFor(sampleTask, false);
            when(tasks.findById(10L)).thenReturn(Optional.of(sampleTask));
            when(mapper.toResponse(sampleTask, TestFixtures.TODAY)).thenReturn(expected);

            assertEquals(expected, service.getById(10L));
        }

        @Test
        void shouldThrowNotFound_whenGetByIdMissing() {
            when(tasks.findById(99L)).thenReturn(Optional.empty());

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> service.getById(99L));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("Task 99 not found", ex.getMessage());
        }
    }

    @Nested
    @DisplayName("create")
    class CreateTests {

        @ParameterizedTest(name = "dueDate={0}")
        @MethodSource("com.taskmanager.service.TaskServiceTest#validCreateDueDates")
        void shouldCreateTask_whenDueDateIsNullOrToday(LocalDate dueDate) {
            CreateTaskRequest req = TestFixtures.createTaskRequest(
                    "Scheduled task", null, null, 1L, dueDate, null);
            Task entity = TestFixtures.task(
                    "Scheduled task", null, TaskStatus.TODO, alice, dueDate, TaskPriority.MEDIUM);
            Task saved = TestFixtures.taskWithId(
                    11L, "Scheduled task", null, TaskStatus.TODO, alice, dueDate, TaskPriority.MEDIUM);
            TaskResponse expected = responseFor(saved, false);

            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(mapper.toEntity(req, alice)).thenReturn(entity);
            when(tasks.save(entity)).thenReturn(saved);
            when(mapper.toResponse(saved, TestFixtures.TODAY)).thenReturn(expected);

            assertEquals(expected, service.create(req));
            verify(dueDateValidator).validateNotPast(dueDate, null, TestFixtures.TODAY);
            verify(tasks).save(entity);
        }

        @Test
        void shouldThrowBadRequest_whenCreateDueDateInPast() {
            CreateTaskRequest req = TestFixtures.createTaskRequest(
                    "Late", null, TaskStatus.TODO, 1L, TestFixtures.YESTERDAY, TaskPriority.HIGH);
            doThrow(new BadRequestException("dueDate must not be in the past"))
                    .when(dueDateValidator).validateNotPast(TestFixtures.YESTERDAY, null, TestFixtures.TODAY);

            BadRequestException ex = assertThrows(BadRequestException.class, () -> service.create(req));

            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals("dueDate must not be in the past", ex.getMessage());
            verifyNoInteractions(userLookup, tasks);
        }

        @Test
        void shouldThrowNotFound_whenCreateOwnerMissing() {
            CreateTaskRequest req = TestFixtures.createTaskRequest(
                    "Orphan", null, null, 404L, TestFixtures.TOMORROW, null);
            when(userLookup.findOrThrow(404L)).thenThrow(new ResourceNotFoundException("User", 404L));

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> service.create(req));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("User 404 not found", ex.getMessage());
            verify(tasks, never()).save(any());
        }
    }

    @Nested
    @DisplayName("update (PUT)")
    class UpdateTests {

        @Test
        void shouldUpdateTask_whenKeepingStoredPastDueDate() {
            Task overdueTask = TestFixtures.taskWithId(
                    12L, "Old", "Desc", TaskStatus.TODO, alice, TestFixtures.PAST, TaskPriority.LOW);
            UpdateTaskRequest req = TestFixtures.updateTaskRequest(
                    "Updated", "New desc", TaskStatus.IN_PROGRESS, 1L, TestFixtures.PAST, TaskPriority.HIGH);
            TaskResponse expected = new TaskResponse(
                    12L, "Updated", "New desc", TaskStatus.IN_PROGRESS, 1L, TestFixtures.PAST, TaskPriority.HIGH, true);

            when(tasks.findById(12L)).thenReturn(Optional.of(overdueTask));
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(mapper.applyUpdate(overdueTask, req, alice)).thenReturn(overdueTask);
            when(tasks.save(overdueTask)).thenReturn(overdueTask);
            when(mapper.toResponse(overdueTask, TestFixtures.TODAY)).thenReturn(expected);

            assertEquals(expected, service.update(12L, req));
            verify(dueDateValidator).validateNotPast(TestFixtures.PAST, TestFixtures.PAST, TestFixtures.TODAY);
            verify(tasks).save(overdueTask);
        }

        @Test
        void shouldThrowNotFound_whenUpdateMissingTask() {
            UpdateTaskRequest req = TestFixtures.updateTaskRequest(
                    "Title", null, TaskStatus.DONE, 1L, TestFixtures.TOMORROW, TaskPriority.MEDIUM);
            when(tasks.findById(99L)).thenReturn(Optional.empty());

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> service.update(99L, req));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("Task 99 not found", ex.getMessage());
            verifyNoInteractions(userLookup);
        }

        @Test
        void shouldThrowNotFound_whenUpdateOwnerMissing() {
            UpdateTaskRequest req = TestFixtures.updateTaskRequest(
                    "Title", null, TaskStatus.DONE, 888L, TestFixtures.TOMORROW, TaskPriority.MEDIUM);
            when(tasks.findById(10L)).thenReturn(Optional.of(sampleTask));
            when(userLookup.findOrThrow(888L)).thenThrow(new ResourceNotFoundException("User", 888L));

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> service.update(10L, req));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("User 888 not found", ex.getMessage());
            verify(tasks, never()).save(any());
        }

        @Test
        void shouldThrowBadRequest_whenUpdateChangesToDifferentPastDueDate() {
            UpdateTaskRequest req = TestFixtures.updateTaskRequest(
                    "Updated", null, TaskStatus.DONE, 1L, TestFixtures.YESTERDAY, null);
            when(tasks.findById(10L)).thenReturn(Optional.of(sampleTask));
            doThrow(new BadRequestException("dueDate must not be in the past"))
                    .when(dueDateValidator)
                    .validateNotPast(TestFixtures.YESTERDAY, TestFixtures.TOMORROW, TestFixtures.TODAY);

            BadRequestException ex = assertThrows(BadRequestException.class, () -> service.update(10L, req));

            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals("dueDate must not be in the past", ex.getMessage());
            verify(tasks, never()).save(any());
            verifyNoInteractions(userLookup);
        }
    }

    @Nested
    @DisplayName("patch (PATCH)")
    class PatchTests {

        @Test
        void shouldThrowNotFound_whenPatchMissingTask() {
            PatchTaskRequest req = TestFixtures.patchTaskRequest("Title", null, null, null, null, null);
            when(tasks.findById(99L)).thenReturn(Optional.empty());

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> service.patch(99L, req));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("Task 99 not found", ex.getMessage());
            verify(tasks, never()).save(any());
        }

        @Test
        void shouldThrowBadRequest_whenPatchChangesToPastDueDate() {
            PatchTaskRequest req = TestFixtures.patchTaskRequest(null, null, null, null, TestFixtures.YESTERDAY, null);
            when(tasks.findById(10L)).thenReturn(Optional.of(sampleTask));
            doThrow(new BadRequestException("dueDate must not be in the past"))
                    .when(dueDateValidator)
                    .validateNotPast(TestFixtures.YESTERDAY, TestFixtures.TOMORROW, TestFixtures.TODAY);

            BadRequestException ex = assertThrows(BadRequestException.class, () -> service.patch(10L, req));

            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals("dueDate must not be in the past", ex.getMessage());
            verify(tasks, never()).save(any());
        }

        @Test
        void shouldPatchKeepingStoredPastDueDate_whenDueDateUnchanged() {
            Task overdueTask = TestFixtures.taskWithId(
                    12L, "Old", "Desc", TaskStatus.TODO, alice, TestFixtures.PAST, TaskPriority.LOW);
            PatchTaskRequest req = TestFixtures.patchTaskRequest(null, "New desc", null, null, TestFixtures.PAST, null);
            TaskResponse expected = new TaskResponse(
                    12L, "Old", "New desc", TaskStatus.TODO, 1L, TestFixtures.PAST, TaskPriority.LOW, true);

            when(tasks.findById(12L)).thenReturn(Optional.of(overdueTask));
            when(mapper.applyPatch(overdueTask, req, null)).thenReturn(overdueTask);
            when(tasks.save(overdueTask)).thenReturn(overdueTask);
            when(mapper.toResponse(overdueTask, TestFixtures.TODAY)).thenReturn(expected);

            assertEquals(expected, service.patch(12L, req));
            verify(dueDateValidator).validateNotPast(TestFixtures.PAST, TestFixtures.PAST, TestFixtures.TODAY);
            verify(tasks).save(overdueTask);
        }

        @Test
        void shouldPatchWithoutUserLookup_whenUserIdNull() {
            PatchTaskRequest req = TestFixtures.patchTaskRequest("Renamed", null, null, null, null, null);
            TaskResponse expected = new TaskResponse(
                    10L, "Renamed", "Details", TaskStatus.TODO, 1L, TestFixtures.TOMORROW, TaskPriority.MEDIUM, false);

            when(tasks.findById(10L)).thenReturn(Optional.of(sampleTask));
            when(mapper.applyPatch(sampleTask, req, null)).thenReturn(sampleTask);
            when(tasks.save(sampleTask)).thenReturn(sampleTask);
            when(mapper.toResponse(sampleTask, TestFixtures.TODAY)).thenReturn(expected);

            assertEquals(expected, service.patch(10L, req));
            verifyNoInteractions(userLookup);
            verify(tasks).save(sampleTask);
        }

        @Test
        void shouldThrowBadRequest_whenPatchBodyEmpty() {
            PatchTaskRequest empty = TestFixtures.patchTaskRequest(null, null, null, null, null, null);

            BadRequestException ex = assertThrows(BadRequestException.class, () -> service.patch(10L, empty));

            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals("At least one field must be provided", ex.getMessage());
            verifyNoInteractions(tasks, userLookup, dueDateValidator);
        }

        @Test
        void shouldPatchAllFields_whenUserProvided() {
            User bob = TestFixtures.userWithId(2L, "Bob", "bob@example.com");
            PatchTaskRequest req = TestFixtures.patchTaskRequest(
                    "New title", "New desc", TaskStatus.IN_PROGRESS, 2L, TestFixtures.FUTURE, TaskPriority.HIGH);
            TaskResponse expected = new TaskResponse(
                    10L, "New title", "New desc", TaskStatus.IN_PROGRESS, 2L, TestFixtures.FUTURE, TaskPriority.HIGH,
                    false);

            when(tasks.findById(10L)).thenReturn(Optional.of(sampleTask));
            when(userLookup.findOrThrow(2L)).thenReturn(bob);
            when(mapper.applyPatch(sampleTask, req, bob)).thenReturn(sampleTask);
            when(tasks.save(sampleTask)).thenReturn(sampleTask);
            when(mapper.toResponse(sampleTask, TestFixtures.TODAY)).thenReturn(expected);

            assertEquals(expected, service.patch(10L, req));
            verify(userLookup).findOrThrow(2L);
            verify(tasks).save(sampleTask);
        }

        @Test
        void shouldThrowNotFound_whenPatchTaskOwnerMissing() {
            PatchTaskRequest req = TestFixtures.patchTaskRequest(null, null, null, 999L, null, null);
            when(tasks.findById(10L)).thenReturn(Optional.of(sampleTask));
            when(userLookup.findOrThrow(999L)).thenThrow(new ResourceNotFoundException("User", 999L));

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> service.patch(10L, req));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("User 999 not found", ex.getMessage());
            verify(tasks, never()).save(any());
        }
    }

    @Nested
    @DisplayName("delete")
    class DeleteTests {

        @Test
        void shouldDeleteTask_whenExists() {
            when(tasks.findById(10L)).thenReturn(Optional.of(sampleTask));

            service.delete(10L);

            verify(tasks).delete(sampleTask);
        }

        @Test
        void shouldThrowNotFound_whenDeleteMissingTask() {
            when(tasks.findById(99L)).thenReturn(Optional.empty());

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> service.delete(99L));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("Task 99 not found", ex.getMessage());
            verify(tasks, never()).delete(any(Task.class));
        }
    }
}
