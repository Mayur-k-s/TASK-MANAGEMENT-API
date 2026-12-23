package com.taskmanager.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.taskmanager.dto.response.TaskPageResponse;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.service.TaskService;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Tag("slice")
@WebMvcTest(TaskController.class)
@ActiveProfiles("test")
@DisplayName("TaskController HTTP slice")
class TaskControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TaskService service;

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

    @Nested
    @DisplayName("search and read (GET)")
    class SearchAndReadTests {

        @Test
        void shouldReturnTasksListAndForwardFilters_whenSearchingTasks() throws Exception {
            TaskResponse task = new TaskResponse(
                    10L, "Audit", "Check DB", TaskStatus.TODO, 1L,
                    LocalDate.of(2026, 12, 20), TaskPriority.HIGH, false);
            when(service.searchPage(TaskStatus.TODO, 1L, TaskPriority.HIGH, true, "dueDate", null, null))
                    .thenReturn(new TaskPageResponse(List.of(task), null));

            mockMvc.perform(get("/api/tasks")
                            .param("status", "TODO")
                            .param("userId", "1")
                            .param("priority", "HIGH")
                            .param("overdue", "true")
                            .param("sort", "dueDate"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].id").value(10))
                    .andExpect(jsonPath("$.items[0].dueDate").value("2026-12-20"))
                    .andExpect(jsonPath("$.items[0].priority").value("HIGH"))
                    .andExpect(jsonPath("$.items[0].overdue").value(false))
                    .andExpect(jsonPath("$.nextCursor").doesNotExist());

            verify(service).searchPage(TaskStatus.TODO, 1L, TaskPriority.HIGH, true, "dueDate", null, null);
        }

        @Test
        void shouldReturn400_whenSearchPriorityInvalid() throws Exception {
            mockMvc.perform(get("/api/tasks").param("priority", "URGENT"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message", containsString("[LOW, MEDIUM, HIGH]")));

            verifyNoInteractions(service);
        }

        @Test
        void shouldReturn400_whenSearchSortInvalid() throws Exception {
            when(service.searchPage(null, null, null, null, "title", null, null))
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

        @Test
        void shouldReturn404_whenGetTaskMissing() throws Exception {
            when(service.getById(999L)).thenThrow(new ResourceNotFoundException("Task", 999L));

            mockMvc.perform(get("/api/tasks/999"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message").value("Task 999 not found"));
        }

        @Test
        void shouldReturn400_whenGetTaskIdNotNumeric() throws Exception {
            mockMvc.perform(get("/api/tasks/abc"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value("Invalid value 'abc' for parameter 'id'"));

            verifyNoInteractions(service);
        }
    }

    @Nested
    @DisplayName("create (POST)")
    class CreateTests {

        @Test
        void shouldReturn201_whenCreateTaskValid() throws Exception {
            when(service.create(any())).thenReturn(new TaskResponse(
                    11L, "New task", "Desc", TaskStatus.TODO, 1L,
                    LocalDate.of(2026, 12, 20), TaskPriority.LOW, false));

            mockMvc.perform(post("/api/tasks")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"title":"New task","description":"Desc","userId":1,"dueDate":"2026-12-20","priority":"LOW"}
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(11))
                    .andExpect(jsonPath("$.title").value("New task"))
                    .andExpect(jsonPath("$.description").value("Desc"))
                    .andExpect(jsonPath("$.status").value("TODO"))
                    .andExpect(jsonPath("$.userId").value(1))
                    .andExpect(jsonPath("$.dueDate").value("2026-12-20"))
                    .andExpect(jsonPath("$.priority").value("LOW"))
                    .andExpect(jsonPath("$.overdue").value(false))
                    .andExpect(jsonPath("$.size()").value(8));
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
        @MethodSource("com.taskmanager.controller.TaskControllerWebMvcTest#unreadableTaskPayloads")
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
    }

    @Nested
    @DisplayName("update and patch (PUT / PATCH)")
    class UpdateAndPatchTests {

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
    }

    @Nested
    @DisplayName("delete and CORS preflight")
    class DeleteAndCorsTests {

        @Test
        void shouldReturn204_whenDeleteTask() throws Exception {
            doNothing().when(service).delete(10L);

            mockMvc.perform(delete("/api/tasks/10"))
                    .andExpect(status().isNoContent())
                    .andExpect(content().string(""));
        }

        @Test
        void shouldAllowConfiguredCorsPreflightOrigin_andRejectDisallowedOrigin() throws Exception {
            mockMvc.perform(options("/api/tasks")
                            .header("Origin", "http://localhost:3000")
                            .header("Access-Control-Request-Method", "GET"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));

            mockMvc.perform(options("/api/tasks")
                            .header("Origin", "https://untrusted.example.com")
                            .header("Access-Control-Request-Method", "GET"))
                    .andExpect(status().isForbidden());
        }
    }
}
