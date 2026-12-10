package com.taskmanager.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.taskmanager.dto.response.CreateTaskResponse;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.service.TaskService;
import com.taskmanager.testsupport.TestFixtures;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Tag("slice")
@WebMvcTest(TaskController.class)
@ActiveProfiles("test")
class TaskControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TaskService service;

    @Test
    void shouldReturnTasksListAndForwardFilters_whenSearchingTasks() throws Exception {
        TaskResponse task = new TaskResponse(
                10L, "Audit", "Check DB", TaskStatus.TODO, 1L,
                LocalDate.of(2026, 12, 20), TaskPriority.HIGH, false);
        when(service.search(TaskStatus.TODO, 1L, TaskPriority.HIGH, true, "dueDate"))
                .thenReturn(List.of(task));

        mockMvc.perform(get("/api/tasks")
                        .param("status", "TODO")
                        .param("userId", "1")
                        .param("priority", "HIGH")
                        .param("overdue", "true")
                        .param("sort", "dueDate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].dueDate").value("2026-12-20"))
                .andExpect(jsonPath("$[0].priority").value("HIGH"))
                .andExpect(jsonPath("$[0].overdue").value(false));

        verify(service).search(TaskStatus.TODO, 1L, TaskPriority.HIGH, true, "dueDate");
    }

    @ParameterizedTest(name = "{0}={1} -> 400")
    @MethodSource("invalidEnumSearchParams")
    void shouldReturn400_whenSearchEnumQueryParamInvalid(
            String paramName, String badValue, String expectedValidValues) throws Exception {
        mockMvc.perform(get("/api/tasks").param(paramName, badValue))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message", containsString(expectedValidValues)));

        verifyNoInteractions(service);
    }

    static Stream<Arguments> invalidEnumSearchParams() {
        return Stream.of(
                Arguments.of("priority", "URGENT", "[LOW, MEDIUM, HIGH]"),
                Arguments.of("status", "todo", "[TODO, IN_PROGRESS, DONE]")
        );
    }

    @Test
    void shouldReturn400_whenSearchSortInvalid() throws Exception {
        when(service.search(null, null, null, null, "title"))
                .thenThrow(new BadRequestException("sort must be priority or dueDate"));

        mockMvc.perform(get("/api/tasks").param("sort", "title"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("sort must be priority or dueDate"));
    }

    @Test
    void shouldReturnTask_whenGetByIdExists() throws Exception {
        when(service.getById(10L)).thenReturn(new TaskResponse(
                10L, "Write API", null, TaskStatus.IN_PROGRESS, 1L, null, TaskPriority.MEDIUM, false));

        mockMvc.perform(get("/api/tasks/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.overdue").value(false));
    }

    @ParameterizedTest(name = "taskId={0} -> 404")
    @ValueSource(longs = {0L, -1L, 999L})
    void shouldReturn404_whenGetTaskByIdZeroNegativeOrMissing(Long id) throws Exception {
        when(service.getById(id)).thenThrow(new ResourceNotFoundException("Task", id));

        mockMvc.perform(get("/api/tasks/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Task " + id + " not found"));
    }

    @ParameterizedTest(name = "taskId={0} -> 400")
    @ValueSource(strings = {"abc", "9223372036854775808"})
    void shouldReturn400_whenGetTaskByIdNonNumericOrExceedsLongMax(String rawId) throws Exception {
        mockMvc.perform(get("/api/tasks/" + rawId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value '" + rawId + "' for parameter 'id'"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn201_whenCreateTaskValid() throws Exception {
        when(service.create(any())).thenReturn(new CreateTaskResponse(
                11L, "New task", "Desc", TaskStatus.TODO, 1L,
                LocalDate.of(2026, 12, 20), TaskPriority.LOW, false));

        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"New task","description":"Desc","userId":1,"dueDate":"2026-12-20","priority":"LOW"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.status").value("TODO"))
                .andExpect(jsonPath("$.priority").value("LOW"));
    }

    @ParameterizedTest(name = "accepted boundary: {0}")
    @MethodSource("validTaskBoundaries")
    void shouldReturn201_whenTaskTitleOrDescriptionAtMaxLength(
            String title, String description) throws Exception {
        when(service.create(any())).thenReturn(new CreateTaskResponse(
                12L, title, description, TaskStatus.TODO, 1L, null, TaskPriority.MEDIUM, false));

        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.taskJson(title, description, 1L)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value(title));

        verify(service).create(TestFixtures.createTaskRequest(title, description, null, 1L, null, null));
    }

    static Stream<Arguments> validTaskBoundaries() {
        return Stream.of(
                Arguments.of(Named.of("title 100 chars", "t".repeat(100)), null),
                Arguments.of(Named.of("description 500 chars", "Valid title"), "d".repeat(500))
        );
    }

    @ParameterizedTest(name = "rejected boundary: {0}")
    @MethodSource("invalidTaskBoundaries")
    void shouldReturn400WithExactMessage_whenTaskLengthExceedsLimit(
            String title, String description, String errorField, String expectedMessage) throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.taskJson(title, description, 1L)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors." + errorField).value(expectedMessage));

        verifyNoInteractions(service);
    }

    static Stream<Arguments> invalidTaskBoundaries() {
        return Stream.of(
                Arguments.of(Named.of("title 101 chars", "t".repeat(101)), null,
                        "title", "title must be at most 100 characters"),
                Arguments.of(Named.of("description 501 chars", "Valid title"), "d".repeat(501),
                        "description", "description must be at most 500 characters")
        );
    }

    @Test
    void shouldReturn400_whenCreateTaskMissingRequiredFields() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.title").value("title is required"))
                .andExpect(jsonPath("$.errors.userId").value("userId is required"));

        verifyNoInteractions(service);
    }

    @ParameterizedTest(name = "unreadable task field: {0}")
    @MethodSource("unreadableTaskPayloads")
    void shouldReturn400_whenCreateTaskHasUnreadableDateOrEnum(
            String payload, String expectedMessage) throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(expectedMessage));

        verifyNoInteractions(service);
    }

    static Stream<Arguments> unreadableTaskPayloads() {
        return Stream.of(
                Arguments.of(Named.of("invalid dueDate",
                        """
                        {"title":"T","userId":1,"dueDate":"20-12-2026"}
                        """),
                        "Invalid date format. Expected yyyy-MM-dd (e.g. 2026-12-20)"),
                Arguments.of(Named.of("invalid priority",
                        """
                        {"title":"T","userId":1,"priority":"URGENT"}
                        """),
                        "Invalid priority value. Valid priorities: [LOW, MEDIUM, HIGH]")
        );
    }

    @Test
    void shouldReturn400_whenCreateTaskRequestBodyEmpty() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message", containsString("Request body is missing")));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn201_whenCreateTaskIncludesUnknownExtraFields() throws Exception {
        when(service.create(any())).thenReturn(new CreateTaskResponse(
                13L, "Task Extra", null, TaskStatus.TODO, 1L, null, TaskPriority.MEDIUM, false));

        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Task Extra","userId":1,"extraFlag":true}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(13))
                .andExpect(jsonPath("$.title").value("Task Extra"));
    }

    @Test
    void shouldReturn404_whenCreateTaskOwnerMissing() throws Exception {
        when(service.create(any())).thenThrow(new ResourceNotFoundException("User", 999L));

        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Orphan","userId":999}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User 999 not found"));
    }

    @Test
    void shouldReturn200_whenUpdateTaskValid() throws Exception {
        when(service.update(eq(10L), any())).thenReturn(new TaskResponse(
                10L, "Updated", null, TaskStatus.DONE, 2L, null, TaskPriority.MEDIUM, false));

        mockMvc.perform(put("/api/tasks/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Updated","status":"DONE","userId":2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.userId").value(2));
    }

    @Test
    void shouldReturn200_whenPatchTaskValid() throws Exception {
        when(service.patch(eq(10L), any())).thenReturn(new TaskResponse(
                10L, "Patched", null, TaskStatus.IN_PROGRESS, 1L, null, TaskPriority.HIGH, false));

        mockMvc.perform(patch("/api/tasks/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Patched","status":"IN_PROGRESS"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Patched"));
    }

    @Test
    void shouldReturn400_whenPatchTaskTitleBlank() throws Exception {
        mockMvc.perform(patch("/api/tasks/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.title").value("title must not be blank"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn204_whenDeleteTask() throws Exception {
        doNothing().when(service).delete(10L);

        mockMvc.perform(delete("/api/tasks/10"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void shouldReturn405_whenUnsupportedMethodCalledOnTasksCollection() throws Exception {
        mockMvc.perform(put("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn415_whenCreateTaskContentTypeUnsupported() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.message", containsString("not supported")));

        verifyNoInteractions(service);
    }
}
