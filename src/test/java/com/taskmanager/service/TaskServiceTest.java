package com.taskmanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.taskmanager.exception.unchecked.ApiException;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class TaskServiceTest {

    private UserService userService;
    private TaskService service;
    private User mayur;
    private User rahul;

    @BeforeEach
    void setUp() {
        FakeTaskRepository tasks = new FakeTaskRepository();
        userService = new UserService(new FakeUserRepository(), tasks);
        service = new TaskService(tasks, userService);

        mayur = userService.create(new User(null, "Mayur", "mayur@example.com"));
        rahul = userService.create(new User(null, "Rahul", "rahul@example.com"));
    }

    @Test
    void createDefaultsStatusToTodo() {
        Task created = service.create(new Task(null, "Write README", "Docs", null, mayur.id()));

        assertEquals(1L, created.id());
        assertEquals(TaskStatus.TODO, created.status());
    }

    @Test
    void createKeepsGivenStatus() {
        Task created = service.create(new Task(null, "ml", null, TaskStatus.IN_PROGRESS, mayur.id()));

        assertEquals(TaskStatus.IN_PROGRESS, created.status());
    }

    @Test
    void createForMissingUserIsNotFound() {
        ApiException ex = assertThrows(ApiException.class,
                () -> service.create(new Task(null, "Orphan", null, null, 99L)));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void getByIdForMissingTaskIsNotFound() {
        ApiException ex = assertThrows(ApiException.class, () -> service.getById(42L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void searchFiltersByStatusAndUser() {
        service.create(new Task(null, "t1", null, TaskStatus.TODO, mayur.id()));
        service.create(new Task(null, "t2", null, TaskStatus.DONE, mayur.id()));
        service.create(new Task(null, "t3", null, TaskStatus.DONE, rahul.id()));

        assertEquals(3, service.search(null, null).size());
        assertEquals(2, service.search(TaskStatus.DONE, null).size());
        assertEquals(2, service.search(null, mayur.id()).size());

        List<Task> both = service.search(TaskStatus.DONE, mayur.id());
        assertEquals(1, both.size());
        assertEquals("t2", both.get(0).title());
    }

    @Test
    void searchForUnknownUserReturnsEmptyList() {
        service.create(new Task(null, "t1", null, TaskStatus.TODO, mayur.id()));

        assertEquals(0, service.search(null, 99L).size());
    }

    @Test
    void updateCanReassignOwnerAndChangeStatus() {
        Task created = service.create(new Task(null, "t1", null, TaskStatus.TODO, mayur.id()));

        Task updated = service.update(created.id(),
                new Task(null, "t1", null, TaskStatus.DONE, rahul.id()));

        assertEquals(TaskStatus.DONE, updated.status());
        assertEquals(rahul.id(), updated.userId());
        assertEquals(1, service.search(null, null).size());   // replaced, not duplicated
    }

    @Test
    void deleteRemovesTask() {
        Task created = service.create(new Task(null, "t1", null, null, mayur.id()));

        service.delete(created.id());

        assertThrows(ApiException.class, () -> service.getById(created.id()));
    }

    @Test
    void updateMissingTaskIsNotFound() {
        ApiException ex = assertThrows(ApiException.class,
                () -> service.update(99L,
                        new Task(null, "Missing", null, TaskStatus.TODO, mayur.id())));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void updateTaskWithMissingOwnerIsNotFound() {
        Task created = service.create(new Task(null, "t1", null, TaskStatus.TODO, mayur.id()));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.update(created.id(),
                        new Task(null, "t1", null, TaskStatus.DONE, 99L)));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void deleteMissingTaskIsNotFound() {
        ApiException ex = assertThrows(ApiException.class, () -> service.delete(99L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }
}
