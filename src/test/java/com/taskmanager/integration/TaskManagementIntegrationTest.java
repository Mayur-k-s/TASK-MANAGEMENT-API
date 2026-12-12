package com.taskmanager.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.repository.UserRepository;
import com.taskmanager.testsupport.TestFixtures;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Task Management API integration")
class TaskManagementIntegrationTest {

    @TestConfiguration
    static class FixedClockTestConfig {
        @Bean
        Clock clock() {
            return TestFixtures.FIXED_CLOCK;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private TaskRepository tasks;

    @Autowired
    private JsonMapper jsonMapper;

    @BeforeEach
    void setUp() {
        tasks.deleteAll();
        users.deleteAll();
    }

    @Test
    void shouldCompleteFullUserAndTaskCrudSearchSortAndDeleteConflictLifecycle() throws Exception {
        long aliceId = createUserViaHttp("  Alice  ", "alice@example.com");
        long bobId = createUserViaHttp("Bob", "bob@example.com");
        assertEquals(2, users.count());
        assertEquals("Alice", users.findById(aliceId).orElseThrow().getName());

        long tLowSoon = createTaskViaHttp("Low Soon", null, "TODO", aliceId,
                TestFixtures.TOMORROW.toString(), "LOW");
        long tHighLate = createTaskViaHttp("High Late", "Detailed note", "IN_PROGRESS", aliceId,
                TestFixtures.FUTURE.toString(), "HIGH");
        long tDefault = createTaskViaHttp("Default Med", null, null, bobId, null, null);

        mockMvc.perform(get("/api/tasks").param("sort", "priority"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(tHighLate))
                .andExpect(jsonPath("$[1].id").value(tDefault))
                .andExpect(jsonPath("$[2].id").value(tLowSoon));

        mockMvc.perform(get("/api/tasks")
                        .param("userId", String.valueOf(aliceId))
                        .param("sort", "dueDate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(tLowSoon))
                .andExpect(jsonPath("$[1].id").value(tHighLate));

        mockMvc.perform(put("/api/tasks/" + tLowSoon)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Reassigned","description":null,"status":"IN_PROGRESS","userId":%d,"dueDate":"%s","priority":"HIGH"}
                                """.formatted(bobId, TestFixtures.FUTURE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(bobId))
                .andExpect(jsonPath("$.priority").value("HIGH"));

        mockMvc.perform(patch("/api/tasks/" + tLowSoon)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DONE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));
        assertEquals(TaskStatus.DONE, tasks.findById(tLowSoon).orElseThrow().getStatus());

        mockMvc.perform(patch("/api/users/" + bobId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson("  Bobby ", "BOB@EXAMPLE.COM")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bobby"))
                .andExpect(jsonPath("$.email").value("BOB@EXAMPLE.COM"));

        mockMvc.perform(delete("/api/users/" + bobId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("User " + bobId + " still has tasks; delete them first"));

        mockMvc.perform(delete("/api/tasks/" + tLowSoon)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/tasks/" + tDefault)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/tasks/" + tHighLate)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/users/" + bobId)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/users/" + aliceId)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/tasks/" + tLowSoon)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/" + aliceId)).andExpect(status().isNotFound());
        assertEquals(0, tasks.count());
        assertEquals(0, users.count());
    }

    @Test
    void shouldEnforceDueDateRulesAndOverdueQueries_whenClockFixed() throws Exception {
        long aliceId = createUserViaHttp("Alice", "alice@example.com");

        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Past","userId":%d,"dueDate":"%s"}
                                """.formatted(aliceId, TestFixtures.YESTERDAY)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("dueDate must not be in the past"));

        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Due Today","userId":%d,"dueDate":"%s"}
                                """.formatted(aliceId, TestFixtures.TODAY)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overdue").value(false));

        User owner = users.findById(aliceId).orElseThrow();
        Task overdueEntity = tasks.save(TestFixtures.task(
                "Already Late", "Bill", TaskStatus.TODO, owner, TestFixtures.YESTERDAY, TaskPriority.HIGH));

        mockMvc.perform(get("/api/tasks").param("overdue", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(overdueEntity.getId()))
                .andExpect(jsonPath("$[0].overdue").value(true));

        mockMvc.perform(patch("/api/tasks/" + overdueEntity.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Still Late"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overdue").value(true));

        mockMvc.perform(put("/api/tasks/" + overdueEntity.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Moved to Done","status":"DONE","userId":%d,"dueDate":"%s","priority":"HIGH"}
                                """.formatted(aliceId, TestFixtures.YESTERDAY)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overdue").value(false));

        mockMvc.perform(get("/api/tasks").param("overdue", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldReturn404_whenDeletingSameTaskTwice() throws Exception {
        long userId = createUserViaHttp("Alice", "alice@example.com");
        long taskId = createTaskViaHttp("Delete twice", null, "TODO", userId, null, null);

        mockMvc.perform(delete("/api/tasks/" + taskId)).andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/tasks/" + taskId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Task " + taskId + " not found"));
    }

    @Test
    void shouldReturn404_whenUpdatingTaskAfterDelete() throws Exception {
        long userId = createUserViaHttp("Alice", "alice@example.com");
        long taskId = createTaskViaHttp("Update after delete", null, "TODO", userId, null, null);
        mockMvc.perform(delete("/api/tasks/" + taskId)).andExpect(status().isNoContent());

        mockMvc.perform(put("/api/tasks/" + taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Updated","status":"DONE","userId":%d}
                                """.formatted(userId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Task " + taskId + " not found"));
    }

    @ParameterizedTest(name = "{0} duplicate case-insensitive email -> 409")
    @ValueSource(strings = {"POST", "PUT", "PATCH"})
    void shouldReturn409_whenDuplicateEmailDiffersOnlyByCase(String method) throws Exception {
        createUserViaHttp("Alice", "alice@example.com");
        long bobId = createUserViaHttp("Bob", "bob@example.com");
        String conflictingEmail = "ALICE@EXAMPLE.COM";
        String body = TestFixtures.userJson("Bob Updated", conflictingEmail);

        var request = switch (method) {
            case "POST" -> post("/api/users");
            case "PUT" -> put("/api/users/" + bobId);
            case "PATCH" -> patch("/api/users/" + bobId);
            default -> throw new IllegalArgumentException("Unexpected method: " + method);
        };

        mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Email " + conflictingEmail + " is already used"));
    }

    @Test
    void shouldReturn201_whenRecreatingUserWithSameEmailAfterDelete() throws Exception {
        long firstId = createUserViaHttp("Alice", "recreate@example.com");
        mockMvc.perform(delete("/api/users/" + firstId)).andExpect(status().isNoContent());

        long recreatedId = createUserViaHttp("Alice Again", "recreate@example.com");

        assertNotEquals(firstId, recreatedId);
        assertEquals(1, users.count());
        assertEquals("recreate@example.com", users.findById(recreatedId).orElseThrow().getEmail());
    }

    @Test
    void shouldReturnUpHealthStatus_whenDatabaseIsReachable() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP"));
    }

    @Test
    void shouldServeFrontendIndexPage_whenRequestingRoot() throws Exception {
        MvcResult rootResult = mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andReturn();
        String forwardedUrl = rootResult.getResponse().getForwardedUrl();
        assertTrue(
                "/index.html".equals(forwardedUrl) || "index.html".equals(forwardedUrl),
                "Expected root to forward to index.html, got: " + forwardedUrl);

        MvcResult pageResult = mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn();

        assertTrue(pageResult.getResponse().getContentAsString().contains("<title>Task Manager</title>"));
    }

    private long createUserViaHttp(String name, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson(name, email)))
                .andExpect(status().isCreated())
                .andReturn();
        Map<String, Object> body = jsonMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        return ((Number) body.get("id")).longValue();
    }

    private long createTaskViaHttp(
            String title,
            String description,
            String statusValue,
            long userId,
            String dueDate,
            String priorityValue) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("description", description);
        if (statusValue != null) {
            payload.put("status", statusValue);
        }
        payload.put("userId", userId);
        if (dueDate != null) {
            payload.put("dueDate", dueDate);
        }
        if (priorityValue != null) {
            payload.put("priority", priorityValue);
        }
        MvcResult result = mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        Map<String, Object> body = jsonMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        return ((Number) body.get("id")).longValue();
    }
}
