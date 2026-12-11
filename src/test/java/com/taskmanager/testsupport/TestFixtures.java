package com.taskmanager.testsupport;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.request.CreateUserRequest;
import com.taskmanager.dto.request.PatchTaskRequest;
import com.taskmanager.dto.request.PatchUserRequest;
import com.taskmanager.dto.request.UpdateTaskRequest;
import com.taskmanager.dto.request.UpdateUserRequest;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** Stateless factories, JSON builders, and fixed-clock dates shared across unit, slice, and integration tests. */
public final class TestFixtures {

    public static final Instant FIXED_INSTANT = Instant.parse("2026-12-10T10:00:00Z");
    public static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);

    public static final LocalDate TODAY = LocalDate.of(2026, 12, 10);
    public static final LocalDate YESTERDAY = TODAY.minusDays(1);
    public static final LocalDate TOMORROW = TODAY.plusDays(1);
    public static final LocalDate PAST = TODAY.minusDays(5);
    public static final LocalDate FUTURE = TODAY.plusDays(5);

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private TestFixtures() {
    }

    public static User user(String name, String email) {
        return new User(name, email);
    }

    public static User userWithId(Long id, String name, String email) {
        User u = new User(name, email);
        setId(u, id);
        return u;
    }

    public static Task task(
            String title,
            String description,
            TaskStatus status,
            User owner,
            LocalDate dueDate,
            TaskPriority priority) {
        return new Task(title, description, status, owner, dueDate, priority);
    }

    public static Task taskWithId(
            Long id,
            String title,
            String description,
            TaskStatus status,
            User owner,
            LocalDate dueDate,
            TaskPriority priority) {
        Task t = new Task(title, description, status, owner, dueDate, priority);
        setId(t, id);
        return t;
    }

    public static CreateUserRequest createUserRequest(String name, String email) {
        return new CreateUserRequest(name, email);
    }

    public static UpdateUserRequest updateUserRequest(String name, String email) {
        return new UpdateUserRequest(name, email);
    }

    public static PatchUserRequest patchUserRequest(String name, String email) {
        return new PatchUserRequest(name, email);
    }

    public static CreateTaskRequest createTaskRequest(
            String title,
            String description,
            TaskStatus status,
            Long userId,
            LocalDate dueDate,
            TaskPriority priority) {
        return new CreateTaskRequest(title, description, status, userId, dueDate, priority);
    }

    public static UpdateTaskRequest updateTaskRequest(
            String title,
            String description,
            TaskStatus status,
            Long userId,
            LocalDate dueDate,
            TaskPriority priority) {
        return new UpdateTaskRequest(title, description, status, userId, dueDate, priority);
    }

    public static PatchTaskRequest patchTaskRequest(
            String title,
            String description,
            TaskStatus status,
            Long userId,
            LocalDate dueDate,
            TaskPriority priority) {
        return new PatchTaskRequest(title, description, status, userId, dueDate, priority);
    }

    public static String userJson(String name, String email) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", name);
        map.put("email", email);
        return JSON.writeValueAsString(map);
    }

    private static void setId(Object entity, Long id) {
        try {
            Field idField = entity.getClass().getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(entity, id);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Failed to set test id on " + entity.getClass(), ex);
        }
    }
}
