package com.taskmanager.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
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

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    private String authHeader;

    @BeforeEach
    void setUp() throws Exception {
        tasks.deleteAll();
        users.deleteAll();
        User admin = users.save(new User("Admin", "admin@system.local", passwordEncoder.encode("secret")));
        authHeader = "Bearer " + loginAndGetToken(admin.getEmail(), "secret");
    }

    @Test
    void shouldCompleteFullUserAndTaskCrudSearchSortAndDeleteConflictLifecycle() throws Exception {
        long aliceId = createUserViaHttp("  Alice  ", "alice@example.com");
        long bobId = createUserViaHttp("Bob", "bob@example.com");
        assertEquals(3, users.count());
        assertEquals("Alice", users.findById(aliceId).orElseThrow().getName());

        long tLowSoon = createTaskViaHttp("Low Soon", null, "TODO", aliceId,
                TestFixtures.TOMORROW.toString(), "LOW");
        long tHighLate = createTaskViaHttp("High Late", "Detailed note", "IN_PROGRESS", aliceId,
                TestFixtures.FUTURE.toString(), "HIGH");
        long tDefault = createTaskViaHttp("Default Med", null, null, bobId, null, null);

        mockMvc.perform(get("/api/tasks").header("Authorization", authHeader).param("sort", "priority"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].id").value(tHighLate))
                .andExpect(jsonPath("$.items[1].id").value(tDefault))
                .andExpect(jsonPath("$.items[2].id").value(tLowSoon));

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", authHeader)
                        .param("userId", String.valueOf(aliceId))
                        .param("sort", "dueDate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(tLowSoon))
                .andExpect(jsonPath("$.items[1].id").value(tHighLate));

        String aliceAuth = "Bearer " + issueTokenForUser(aliceId, "task-management-api", Instant.now().plus(15, ChronoUnit.MINUTES));

        mockMvc.perform(put("/api/tasks/" + tLowSoon)
                        .header("Authorization", aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Reassigned","description":null,"status":"IN_PROGRESS","userId":%d,"dueDate":"%s","priority":"HIGH"}
                                """.formatted(bobId, TestFixtures.FUTURE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(bobId))
                .andExpect(jsonPath("$.priority").value("HIGH"));

        String bobAuth = "Bearer " + issueTokenForUser(bobId, "task-management-api", Instant.now().plus(15, ChronoUnit.MINUTES));

        mockMvc.perform(patch("/api/tasks/" + tLowSoon)
                        .header("Authorization", bobAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DONE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));
        assertEquals(TaskStatus.DONE, tasks.findById(tLowSoon).orElseThrow().getStatus());

        mockMvc.perform(patch("/api/users/" + bobId)
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson("  Bobby ", "BOB@EXAMPLE.COM")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bobby"))
                .andExpect(jsonPath("$.email").value("BOB@EXAMPLE.COM"));

        mockMvc.perform(delete("/api/users/" + bobId).header("Authorization", authHeader))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("User " + bobId + " still has tasks; delete them first"));

        mockMvc.perform(delete("/api/tasks/" + tLowSoon).header("Authorization", bobAuth)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/tasks/" + tDefault).header("Authorization", bobAuth)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/tasks/" + tHighLate).header("Authorization", aliceAuth)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/users/" + bobId).header("Authorization", authHeader)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/users/" + aliceId).header("Authorization", authHeader)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/tasks/" + tLowSoon).header("Authorization", authHeader)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/" + aliceId).header("Authorization", authHeader)).andExpect(status().isNotFound());
        assertEquals(0, tasks.count());
        assertEquals(1, users.count()); // seeded Admin user remains
    }

    @Test
    void shouldEnforceDueDateRulesAndOverdueQueries_whenClockFixed() throws Exception {
        long aliceId = createUserViaHttp("Alice", "alice@example.com");

        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Past","userId":%d,"dueDate":"%s"}
                                """.formatted(aliceId, TestFixtures.YESTERDAY)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("dueDate must not be in the past"));

        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Due Today","userId":%d,"dueDate":"%s"}
                                """.formatted(aliceId, TestFixtures.TODAY)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overdue").value(false));

        User owner = users.findById(aliceId).orElseThrow();
        Task overdueEntity = tasks.save(TestFixtures.task(
                "Already Late", "Bill", TaskStatus.TODO, owner, TestFixtures.YESTERDAY, TaskPriority.HIGH));

        String aliceAuth = "Bearer " + issueTokenForUser(aliceId, "task-management-api", Instant.now().plus(15, ChronoUnit.MINUTES));

        mockMvc.perform(get("/api/tasks").header("Authorization", authHeader).param("overdue", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(overdueEntity.getId()))
                .andExpect(jsonPath("$.items[0].overdue").value(true));

        mockMvc.perform(patch("/api/tasks/" + overdueEntity.getId())
                        .header("Authorization", aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Still Late"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overdue").value(true));

        mockMvc.perform(put("/api/tasks/" + overdueEntity.getId())
                        .header("Authorization", aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Moved to Done","status":"DONE","userId":%d,"dueDate":"%s","priority":"HIGH"}
                                """.formatted(aliceId, TestFixtures.YESTERDAY)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overdue").value(false));

        mockMvc.perform(get("/api/tasks").header("Authorization", authHeader).param("overdue", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void shouldReturn404_whenDeletingSameTaskTwice() throws Exception {
        long userId = createUserViaHttp("Alice", "alice@example.com");
        long taskId = createTaskViaHttp("Delete twice", null, "TODO", userId, null, null);
        String aliceAuth = "Bearer " + issueTokenForUser(userId, "task-management-api", Instant.now().plus(15, ChronoUnit.MINUTES));

        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", aliceAuth)).andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", aliceAuth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Task " + taskId + " not found"));
    }

    @Test
    void shouldReturn404_whenUpdatingTaskAfterDelete() throws Exception {
        long userId = createUserViaHttp("Alice", "alice@example.com");
        long taskId = createTaskViaHttp("Update after delete", null, "TODO", userId, null, null);
        String aliceAuth = "Bearer " + issueTokenForUser(userId, "task-management-api", Instant.now().plus(15, ChronoUnit.MINUTES));
        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", aliceAuth)).andExpect(status().isNoContent());

        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", aliceAuth)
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

        mockMvc.perform(request.header("Authorization", authHeader).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Email " + conflictingEmail + " is already used"));
    }

    @Test
    void shouldReturn201_whenRecreatingUserWithSameEmailAfterDelete() throws Exception {
        long firstId = createUserViaHttp("Alice", "recreate@example.com");
        mockMvc.perform(delete("/api/users/" + firstId).header("Authorization", authHeader)).andExpect(status().isNoContent());

        long recreatedId = createUserViaHttp("Alice Again", "recreate@example.com");

        assertNotEquals(firstId, recreatedId);
        assertEquals(2, users.count());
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

    @Test
    void shouldEnforceJwtAuthStatelessnessAndTaskOwnership() throws Exception {
        User alice = users.save(new User("Alice", "alice.jwt@example.com", passwordEncoder.encode("pass123")));
        User bob = users.save(new User("Bob", "bob.jwt@example.com", passwordEncoder.encode("pass123")));

        // /actuator/health stays open without a token
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // Missing token -> 401 JSON body
        mockMvc.perform(get("/api/tasks"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").exists());

        // Invalid token -> 401 JSON body
        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Expired token -> 401 JSON body
        String expiredToken = issueTokenForUser(
                alice.getId(), "task-management-api", Instant.now().minus(5, ChronoUnit.MINUTES));
        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Wrong issuer -> 401 JSON body
        String wrongIssuerToken = issueTokenForUser(
                alice.getId(), "wrong-issuer", Instant.now().plus(15, ChronoUnit.MINUTES));
        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + wrongIssuerToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Bad login credentials -> 401 JSON body
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice.jwt@example.com","password":"wrong"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Valid login -> RS256 JWT with sub=userId, 15m expiry, stateless (no HttpSession)
        String aliceToken = loginAndGetToken("alice.jwt@example.com", "pass123");
        Jwt decoded = jwtDecoder.decode(aliceToken);
        assertEquals(String.valueOf(alice.getId()), decoded.getSubject());
        assertEquals("task-management-api", decoded.getClaimAsString("iss"));
        assertEquals(900L, ChronoUnit.SECONDS.between(decoded.getIssuedAt(), decoded.getExpiresAt()));

        MvcResult taskListResult = mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andReturn();
        assertNull(taskListResult.getRequest().getSession(false));

        long aliceTaskId = createTaskViaHttp("Alice Owned Task", null, "TODO", alice.getId(), null, null);
        String bobToken = loginAndGetToken("bob.jwt@example.com", "pass123");

        // Bob cannot PUT, PATCH, or DELETE Alice's task -> 403 JSON body
        mockMvc.perform(put("/api/tasks/" + aliceTaskId)
                        .header("Authorization", "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Hijack","status":"DONE","userId":%d}
                                """.formatted(bob.getId())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(patch("/api/tasks/" + aliceTaskId)
                        .header("Authorization", "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DONE"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(delete("/api/tasks/" + aliceTaskId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Alice can update and delete her own task
        mockMvc.perform(patch("/api/tasks/" + aliceTaskId)
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DONE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));

        mockMvc.perform(delete("/api/tasks/" + aliceTaskId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNoContent());

        // Register a brand new user -> 201 + JWT + profile, duplicate -> 409, /me -> 200
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Carol","email":"carol.reg@example.com","password":"password123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Carol"))
                .andExpect(jsonPath("$.email").value("carol.reg@example.com"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        Map<String, Object> regBody = jsonMapper.readValue(
                regResult.getResponse().getContentAsString(), new TypeReference<>() {});
        String carolToken = (String) regBody.get("accessToken");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + carolToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("carol.reg@example.com"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Carol Dup","email":"carol.reg@example.com","password":"password123"}
                                """))
                .andExpect(status().isConflict());
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(username, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andReturn();
        Map<String, Object> body = jsonMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        return (String) body.get("accessToken");
    }

    private String issueTokenForUser(long userId, String issuer, Instant expiresAt) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now.minus(20, ChronoUnit.MINUTES))
                .expiresAt(expiresAt)
                .subject(String.valueOf(userId))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
    }

    private long createUserViaHttp(String name, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users")
                        .header("Authorization", authHeader)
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
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        Map<String, Object> body = jsonMapper.readValue(
                result.getResponse().getContentAsString(), new TypeReference<>() {});
        return ((Number) body.get("id")).longValue();
    }
}
