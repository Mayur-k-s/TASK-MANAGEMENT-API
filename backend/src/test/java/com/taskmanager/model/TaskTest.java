package com.taskmanager.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.taskmanager.testsupport.TestFixtures;
import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@Tag("unit")
class TaskTest {

    @ParameterizedTest(name = "status={0}, dueDate={1} -> overdue={2}")
    @MethodSource("overdueBoundaryCases")
    void shouldComputeOverdueAccurately_whenCheckingDueDateAndStatusBoundaries(
            TaskStatus status, LocalDate dueDate, boolean expectedOverdue) {
        User owner = TestFixtures.userWithId(1L, "Alice", "alice@example.com");
        Task candidate = TestFixtures.taskWithId(
                1L, "Task", null, status, owner, dueDate, TaskPriority.MEDIUM);

        assertEquals(expectedOverdue, candidate.isOverdue(TestFixtures.TODAY));
    }

    static Stream<Arguments> overdueBoundaryCases() {
        return Stream.of(
                Arguments.of(TaskStatus.TODO, TestFixtures.YESTERDAY, true),
                Arguments.of(TaskStatus.DONE, TestFixtures.YESTERDAY, false),
                Arguments.of(TaskStatus.TODO, TestFixtures.TODAY, false),
                Arguments.of(TaskStatus.TODO, null, false)
        );
    }

    @Test
    void shouldDefaultToMedium_whenEffectivePriorityUnset() {
        User owner = TestFixtures.userWithId(1L, "Alice", "alice@example.com");
        Task legacy = TestFixtures.taskWithId(1L, "Task", null, TaskStatus.TODO, owner, null, null);
        Task explicit = TestFixtures.taskWithId(2L, "Task", null, TaskStatus.TODO, owner, null, TaskPriority.HIGH);

        assertEquals(TaskPriority.MEDIUM, legacy.effectivePriority());
        assertEquals(TaskPriority.HIGH, explicit.effectivePriority());
    }
}
