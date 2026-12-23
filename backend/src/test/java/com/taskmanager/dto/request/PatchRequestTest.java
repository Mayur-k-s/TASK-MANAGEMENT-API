package com.taskmanager.dto.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.testsupport.TestFixtures;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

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
                fullTask.requireChangedFields());
        assertEquals(List.of("name"), partialUser.requireChangedFields());
    }

    @Test
    void shouldThrowBadRequest_whenRequireChangedFieldsCalledOnEmptyPatch() {
        PatchTaskRequest emptyTask = TestFixtures.patchTaskRequest(null, null, null, null, null, null);
        PatchUserRequest emptyUser = TestFixtures.patchUserRequest(null, null);

        BadRequestException taskEx = assertThrows(BadRequestException.class, emptyTask::requireChangedFields);
        BadRequestException userEx = assertThrows(BadRequestException.class, emptyUser::requireChangedFields);

        assertEquals(HttpStatus.BAD_REQUEST, taskEx.getStatus());
        assertEquals("At least one field must be provided", taskEx.getMessage());
        assertEquals(HttpStatus.BAD_REQUEST, userEx.getStatus());
        assertEquals("At least one field must be provided", userEx.getMessage());
    }

    @Test
    void shouldWrapReflectiveFailureInIllegalState_whenAccessorThrows() {
        PatchUserRequest failing = mock(PatchUserRequest.class, CALLS_REAL_METHODS);
        when(failing.name()).thenThrow(new IllegalStateException("accessor failure"));

        IllegalStateException ex = assertThrows(IllegalStateException.class, failing::changedFields);

        assertEquals("Could not inspect PATCH field name", ex.getMessage());
    }
}
