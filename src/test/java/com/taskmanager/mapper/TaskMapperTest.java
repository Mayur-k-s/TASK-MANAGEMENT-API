package com.taskmanager.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.request.PatchTaskRequest;
import com.taskmanager.dto.request.UpdateTaskRequest;
import com.taskmanager.dto.response.CreateTaskResponse;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.testsupport.TestFixtures;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@Tag("unit")
class TaskMapperTest {

    private TaskMapper mapper;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        mapper = new TaskMapper(TestFixtures.FIXED_CLOCK);
        alice = TestFixtures.userWithId(1L, "Alice", "alice@example.com");
        bob = TestFixtures.userWithId(2L, "Bob", "bob@example.com");
    }

    @Test
    void shouldDefaultStatusToTodoAndPriorityToMedium_whenNullOnCreate() {
        CreateTaskRequest req = TestFixtures.createTaskRequest(
                "Plan", null, null, 1L, TestFixtures.TOMORROW, null);

        Task entity = mapper.toEntity(req, alice);

        assertNull(entity.getId());
        assertEquals("Plan", entity.getTitle());
        assertNull(entity.getDescription());
        assertEquals(TaskStatus.TODO, entity.getStatus());
        assertEquals(alice, entity.getUser());
        assertEquals(TestFixtures.TOMORROW, entity.getDueDate());
        assertEquals(TaskPriority.MEDIUM, entity.getPriority());
    }

    @Test
    void shouldPreserveExplicitStatusAndPriority_whenProvidedOnCreate() {
        CreateTaskRequest req = TestFixtures.createTaskRequest(
                "Build", "Details", TaskStatus.IN_PROGRESS, 1L, TestFixtures.TODAY, TaskPriority.HIGH);

        Task entity = mapper.toEntity(req, alice);

        assertEquals(TaskStatus.IN_PROGRESS, entity.getStatus());
        assertEquals(TaskPriority.HIGH, entity.getPriority());
    }

    @Test
    void shouldReplaceFieldsAndDefaultNullPriority_whenApplyingUpdate() {
        Task existing = TestFixtures.taskWithId(
                7L, "Old", "Old desc", TaskStatus.TODO, alice, TestFixtures.TOMORROW, TaskPriority.HIGH);
        UpdateTaskRequest req = TestFixtures.updateTaskRequest(
                "New", null, TaskStatus.DONE, 2L, null, null);

        Task updated = mapper.applyUpdate(existing, req, bob);

        assertEquals("New", updated.getTitle());
        assertNull(updated.getDescription());
        assertEquals(TaskStatus.DONE, updated.getStatus());
        assertEquals(bob, updated.getUser());
        assertNull(updated.getDueDate());
        assertEquals(TaskPriority.MEDIUM, updated.getPriority());
    }

    @Test
    void shouldApplyAllNonNullPatchFields_whenAllProvided() {
        Task existing = TestFixtures.taskWithId(
                7L, "Old", "Old desc", TaskStatus.TODO, alice, TestFixtures.TODAY, TaskPriority.LOW);

        mapper.applyPatch(existing, TestFixtures.patchTaskRequest(
                "New", "New desc", TaskStatus.IN_PROGRESS, 2L, TestFixtures.FUTURE, TaskPriority.HIGH), bob);

        assertEquals("New", existing.getTitle());
        assertEquals("New desc", existing.getDescription());
        assertEquals(TaskStatus.IN_PROGRESS, existing.getStatus());
        assertEquals(bob, existing.getUser());
        assertEquals(TestFixtures.FUTURE, existing.getDueDate());
        assertEquals(TaskPriority.HIGH, existing.getPriority());
    }

    @Test
    void shouldLeaveFieldsUnchanged_whenPatchHasAllNulls() {
        Task existing = TestFixtures.taskWithId(
                7L, "Old", "Old desc", TaskStatus.TODO, alice, TestFixtures.TODAY, TaskPriority.HIGH);

        mapper.applyPatch(existing, TestFixtures.patchTaskRequest(null, null, null, null, null, null), null);

        assertEquals("Old", existing.getTitle());
        assertEquals("Old desc", existing.getDescription());
        assertEquals(TaskStatus.TODO, existing.getStatus());
        assertEquals(alice, existing.getUser());
        assertEquals(TestFixtures.TODAY, existing.getDueDate());
        assertEquals(TaskPriority.HIGH, existing.getPriority());
    }

    @Test
    void shouldDefaultExistingNullPriorityToMedium_whenPatchOmitsPriority() {
        Task legacyLike = TestFixtures.taskWithId(
                8L, "Legacy", null, TaskStatus.TODO, alice, null, null);

        mapper.applyPatch(legacyLike, TestFixtures.patchTaskRequest(
                "Legacy Updated", null, null, null, null, null), null);

        assertEquals(TaskPriority.MEDIUM, legacyLike.getPriority());
    }

    @ParameterizedTest(name = "status={0}, dueDate={1} -> overdue={2}")
    @MethodSource("overdueBoundaryCases")
    void shouldComputeOverdueAccurately_whenCheckingDueDateAndStatusBoundaries(
            TaskStatus status, LocalDate dueDate, boolean expectedOverdue) {
        Task candidate = TestFixtures.taskWithId(1L, "Task", null, status, alice, dueDate, TaskPriority.MEDIUM);

        assertEquals(expectedOverdue, mapper.isOverdue(candidate));
    }

    static Stream<Arguments> overdueBoundaryCases() {
        return Stream.of(
                Arguments.of(TaskStatus.TODO, TestFixtures.YESTERDAY, true),
                Arguments.of(TaskStatus.IN_PROGRESS, TestFixtures.YESTERDAY, true),
                Arguments.of(TaskStatus.DONE, TestFixtures.YESTERDAY, false),
                Arguments.of(TaskStatus.TODO, TestFixtures.TODAY, false),
                Arguments.of(TaskStatus.TODO, TestFixtures.TOMORROW, false),
                Arguments.of(TaskStatus.TODO, null, false)
        );
    }

    @Test
    void shouldMapEntitiesToCreateAndReadResponses() {
        Task overdueTask = TestFixtures.taskWithId(
                9L, "Overdue", "Pay bill", TaskStatus.TODO, alice, TestFixtures.YESTERDAY, null);

        CreateTaskResponse created = mapper.toCreateResponse(overdueTask);
        List<TaskResponse> responses = mapper.toResponseList(List.of(overdueTask));

        assertEquals(new CreateTaskResponse(
                9L, "Overdue", "Pay bill", TaskStatus.TODO, 1L, TestFixtures.YESTERDAY, TaskPriority.MEDIUM, true),
                created);
        assertEquals(List.of(new TaskResponse(
                9L, "Overdue", "Pay bill", TaskStatus.TODO, 1L, TestFixtures.YESTERDAY, TaskPriority.MEDIUM, true)),
                responses);
    }
}
