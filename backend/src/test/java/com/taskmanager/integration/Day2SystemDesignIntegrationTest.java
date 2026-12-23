package com.taskmanager.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.taskmanager.controller.MockEmailController;
import com.taskmanager.model.EmailJob;
import com.taskmanager.model.JobStatus;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.EmailJobRepository;
import com.taskmanager.repository.IdempotencyKeyRepository;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("System Design Day 2: Idempotency, Cursor Paging, and Outbox Jobs")
class Day2SystemDesignIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private TaskRepository tasks;

    @Autowired
    private EmailJobRepository emailJobs;

    @Autowired
    private IdempotencyKeyRepository idempotencyKeys;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private MockEmailController mockEmailController;

    private User alice;
    private String aliceAuth;

    @BeforeEach
    void setUp() throws Exception {
        emailJobs.deleteAll();
        idempotencyKeys.deleteAll();
        tasks.deleteAll();
        users.deleteAll();
        mockEmailController.setFailureRate(0.0);
        mockEmailController.setDelayMs(0L);
        mockEmailController.clearSeenKeys();

        alice = users.save(new User("Alice", "alice.day2@example.com", passwordEncoder.encode("secret")));
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice.day2@example.com","password":"secret"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, Object> body = jsonMapper.readValue(
                loginResult.getResponse().getContentAsString(), new TypeReference<>() {});
        aliceAuth = "Bearer " + body.get("accessToken");
    }

    @Test
    void shouldCreateTaskIdempotentlyAcrossRetriesAndConcurrentRequests() throws Exception {
        String key = UUID.randomUUID().toString();
        String payload = """
                {"title":"Idempotent Task","description":"Once only","userId":%d}
                """.formatted(alice.getId());

        Set<Long> returnedIds = new HashSet<>();
        for (int i = 0; i < 3; i++) {
            MvcResult res = mockMvc.perform(post("/api/tasks")
                            .header("Authorization", aliceAuth)
                            .header("Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isCreated())
                    .andReturn();
            Map<String, Object> json = jsonMapper.readValue(
                    res.getResponse().getContentAsString(), new TypeReference<>() {});
            returnedIds.add(((Number) json.get("id")).longValue());
        }

        // Parallel duplicate requests with the same key
        String parallelKey = UUID.randomUUID().toString();
        String parallelPayload = """
                {"title":"Parallel Idempotent Task","description":"Once only","userId":%d}
                """.formatted(alice.getId());
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Long> call = () -> {
                MvcResult res = mockMvc.perform(post("/api/tasks")
                                .header("Authorization", aliceAuth)
                                .header("Idempotency-Key", parallelKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(parallelPayload))
                        .andExpect(status().isCreated())
                        .andReturn();
                Map<String, Object> json = jsonMapper.readValue(
                        res.getResponse().getContentAsString(), new TypeReference<>() {});
                return ((Number) json.get("id")).longValue();
            };
            List<Future<Long>> futures = pool.invokeAll(List.of(call, call));
            assertEquals(futures.get(0).get(), futures.get(1).get());
        } finally {
            pool.shutdown();
        }

        assertEquals(1, returnedIds.size());
        assertEquals(2, tasks.count());
        assertEquals(2, emailJobs.count());

        // Same title & user without same Idempotency-Key while active -> 409 Conflict
        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"idempotent task","userId":%d}
                                """.formatted(alice.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Once the existing task is marked DONE, creating the same title again succeeds (201)
        Long existingTaskId = returnedIds.iterator().next();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/tasks/" + existingTaskId)
                        .header("Authorization", aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DONE"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"idempotent task","userId":%d}
                                """.formatted(alice.getId())))
                .andExpect(status().isCreated());

        // Same key with a different body -> 422
        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", aliceAuth)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Different Body","userId":%d}
                                """.formatted(alice.getId())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    void shouldPageNewestFirstWithCursorWithoutDuplicatesWhenNewTasksCreated() throws Exception {
        for (int i = 1; i <= 25; i++) {
            String status = (i % 2 == 0) ? "TODO" : "DONE";
            mockMvc.perform(post("/api/tasks")
                            .header("Authorization", aliceAuth)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"title":"Task %d","status":"%s","userId":%d}
                                    """.formatted(i, status, alice.getId())))
                    .andExpect(status().isCreated());
        }

        List<Long> seenIds = new ArrayList<>();
        String cursor = null;
        boolean createdExtraMidPaging = false;

        do {
            var req = get("/api/tasks")
                    .header("Authorization", aliceAuth)
                    .param("limit", "10");
            if (cursor != null) {
                req = req.param("after", cursor);
            }
            MvcResult res = mockMvc.perform(req)
                    .andExpect(status().isOk())
                    .andReturn();

            Map<String, Object> page = jsonMapper.readValue(
                    res.getResponse().getContentAsString(), new TypeReference<>() {});
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> items = (List<Map<String, Object>>) page.get("items");
            for (Map<String, Object> item : items) {
                seenIds.add(((Number) item.get("id")).longValue());
            }
            cursor = (String) page.get("nextCursor");

            if (!createdExtraMidPaging) {
                createdExtraMidPaging = true;
                mockMvc.perform(post("/api/tasks")
                                .header("Authorization", aliceAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"title":"Created Mid Paging","status":"TODO","userId":%d}
                                        """.formatted(alice.getId())))
                        .andExpect(status().isCreated());
            }
        } while (cursor != null);

        assertEquals(25, seenIds.size());
        assertEquals(25, new HashSet<>(seenIds).size());
        for (int i = 1; i < seenIds.size(); i++) {
            assertTrue(seenIds.get(i - 1) > seenIds.get(i), "Expected descending ID order");
        }

        // Status filter works with cursor
        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", aliceAuth)
                        .param("status", TaskStatus.TODO.name())
                        .param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.items[0].status").value("TODO"))
                .andExpect(jsonPath("$.nextCursor").isNotEmpty());
    }

    @Test
    void shouldSendOutboxEmailRetryToDeadLetterQueueAndRecoverOnAdminRetry() throws Exception {
        // 1. Mock provider open without token & deduplicates by Idempotency-Key
        mockMvc.perform(post("/mock/email")
                        .header("Idempotency-Key", "direct-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"to":"a@b.com","subject":"Hi","body":"Test"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("sent"));

        mockMvc.perform(post("/mock/email")
                        .header("Idempotency-Key", "direct-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"to":"a@b.com","subject":"Hi","body":"Test"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("duplicate_ignored"));

        // 2. Create task -> saves PENDING email job in outbox
        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Outbox Task","userId":%d}
                                """.formatted(alice.getId())))
                .andExpect(status().isCreated());

        EmailJob job = emailJobs.findAll().getFirst();
        assertEquals(JobStatus.PENDING, job.getStatus());
        assertEquals(0, job.getAttempts());

        // 3. Simulate 5 failures -> exponential backoff -> DEAD
        Instant now = Instant.now();
        for (int attempt = 1; attempt <= 5; attempt++) {
            job.recordFailure("500 provider down", now, 5);
            assertEquals(attempt, job.getAttempts());
        }
        assertEquals(JobStatus.DEAD, job.getStatus());
        emailJobs.save(job);

        // 4. Admin lists DEAD jobs
        mockMvc.perform(get("/api/admin/jobs")
                        .header("Authorization", aliceAuth)
                        .param("status", "DEAD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(job.getId()))
                .andExpect(jsonPath("$[0].status").value("DEAD"));

        // 5. Admin retries dead job -> back to PENDING (attempts=0)
        mockMvc.perform(post("/api/admin/jobs/" + job.getId() + "/retry")
                        .header("Authorization", aliceAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.attempts").value(0));

        EmailJob retried = emailJobs.findById(job.getId()).orElseThrow();
        assertEquals(JobStatus.PENDING, retried.getStatus());
        assertNull(retried.getLastError());
    }
}
