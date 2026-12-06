package com.taskmanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.taskmanager.exception.unchecked.ApiException;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class UserServiceTest {

    private FakeTaskRepository tasks;
    private UserService service;

    @BeforeEach
    void setUp() {
        tasks = new FakeTaskRepository();
        // Constructor injection pays off here: we hand in fakes, no Spring needed.
        service = new UserService(new FakeUserRepository(), tasks);
    }

    @Test
    void createAssignsIdAndStoresUser() {
        User created = service.create(new User(null, "Mayur", "mayur@example.com"));

        assertEquals(1L, created.id());
        assertEquals(1, service.getAll().size());
    }

    @Test
    void createWithDuplicateEmailIsConflict() {
        service.create(new User(null, "Mayur", "mayur@example.com"));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.create(new User(null, "Other", "MAYUR@example.com")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void getByIdForMissingUserIsNotFound() {
        ApiException ex = assertThrows(ApiException.class, () -> service.getById(99L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void updateToAnotherUsersEmailIsConflict() {
        service.create(new User(null, "A", "a@example.com"));
        User b = service.create(new User(null, "B", "b@example.com"));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.update(b.id(), new User(null, "B", "a@example.com")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void updateKeepingOwnEmailIsAllowed() {
        User a = service.create(new User(null, "A", "a@example.com"));

        User updated = service.update(a.id(), new User(null, "A renamed", "a@example.com"));

        assertEquals("A renamed", updated.name());
    }

    @Test
    void deleteUserWhoStillHasTasksIsConflict() {
        User user = service.create(new User(null, "Mayur", "mayur@example.com"));
        tasks.save(new Task(null, "Write README", null, TaskStatus.TODO, user.id()));

        ApiException ex = assertThrows(ApiException.class, () -> service.delete(user.id()));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals(1, service.getAll().size());   // user was not deleted
    }

    @Test
    void deleteUserWithoutTasksRemovesThem() {
        User user = service.create(new User(null, "Mayur", "mayur@example.com"));

        service.delete(user.id());

        assertEquals(0, service.getAll().size());
    }

    @Test
    void updateMissingUserIsNotFound() {
        ApiException ex = assertThrows(ApiException.class,
                () -> service.update(99L, new User(null, "Missing", "missing@example.com")));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void deleteMissingUserIsNotFound() {
        ApiException ex = assertThrows(ApiException.class, () -> service.delete(99L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }
}
