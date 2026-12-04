package com.intern.taskmanager.service;

import com.intern.taskmanager.exception.ApiException;
import com.intern.taskmanager.model.Task;
import com.intern.taskmanager.model.TaskStatus;
import com.intern.taskmanager.repository.TaskRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TaskService {

    private final TaskRepository tasks;
    private final UserService userService;

    public TaskService(TaskRepository tasks, UserService userService) {
        this.tasks = tasks;
        this.userService = userService;
    }

    /** status and userId are optional filters (null = don't filter). */
    public List<Task> search(TaskStatus status, Long userId) {
        return tasks.findAll().stream()
                .filter(t -> status == null || t.status() == status)
                .filter(t -> userId == null || t.userId().equals(userId))
                .toList();
    }

    public Task getById(Long id) {
        return tasks.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Task " + id + " not found"));
    }

    public Task create(Task task) {
        userService.getById(task.userId()); // 404 if the user doesn't exist
        return tasks.save(new Task(null, task.title(), task.description(), statusOrDefault(task), task.userId()));
    }

    public Task update(Long id, Task task) {
        getById(id);
        userService.getById(task.userId());
        return tasks.save(new Task(id, task.title(), task.description(), statusOrDefault(task), task.userId()));
    }

    public void delete(Long id) {
        getById(id);
        tasks.deleteById(id);
    }

    private TaskStatus statusOrDefault(Task task) {
        return task.status() == null ? TaskStatus.TODO : task.status();
    }
}
