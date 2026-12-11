package com.taskmanager.dto.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.testsupport.TestFixtures;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class PatchRequestTest {

    @Test
    void shouldReturnOnlyNonNullFieldNames_whenInspectingPatchRecords() {
        PatchTaskRequest emptyTask = TestFixtures.patchTaskRequest(null, null, null, null, null, null);
        PatchTaskRequest fullTask = TestFixtures.patchTaskRequest(
                "T", "D", TaskStatus.TODO, 1L, TestFixtures.TODAY, TaskPriority.LOW);
        PatchUserRequest partialUser = TestFixtures.patchUserRequest("Mayur", null);

        assertEquals(List.of(), emptyTask.changedFields());
        assertEquals(List.of("title", "description", "status", "userId", "dueDate", "priority"),
                fullTask.changedFields());
        assertEquals(List.of("name"), partialUser.changedFields());
    }

    @Test
    void shouldWrapReflectiveFailureInIllegalState_whenAccessorThrows() {
        PatchUserRequest failing = mock(PatchUserRequest.class, CALLS_REAL_METHODS);
        when(failing.name()).thenThrow(new IllegalStateException("accessor failure"));

        IllegalStateException ex = assertThrows(IllegalStateException.class, failing::changedFields);

        assertEquals("Could not inspect PATCH field name", ex.getMessage());
    }
}
