package com.taskmanager.service;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.request.UpdateTaskRequest;
import com.taskmanager.dto.response.CreateTaskResponse;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.repository.TaskRepository;
import java.util.List;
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
    public List<TaskResponse> search(TaskStatus status, Long userId) {
        return tasks.findAll().stream()
                .filter(t -> status == null || t.status() == status)
                .filter(t -> userId == null || t.userId().equals(userId))
                .map(TaskResponse::from)
                .toList();
    }

    public TaskResponse getById(Long id) {
        return TaskResponse.from(find(id));
    }

    public CreateTaskResponse create(CreateTaskRequest request) {
        userService.getById(request.userId());
        Task saved = tasks.save(toTask(null, request));
        return CreateTaskResponse.from(saved);
    }

    public TaskResponse update(Long id, UpdateTaskRequest request) {
        find(id);
        userService.getById(request.userId());
        Task saved = tasks.save(toTask(id, request));
        return TaskResponse.from(saved);
    }

    public void delete(Long id) {
        find(id);
        tasks.deleteById(id);
    }

    private Task find(Long id) {
        return tasks.findById(id).orElseThrow(() -> new ResourceNotFoundException("Task", id));
    }

    /** Request -> stored model. A missing status becomes TODO. */
    private Task toTask(Long id, CreateTaskRequest request) {
        TaskStatus status = request.status() == null ? TaskStatus.TODO : request.status();
        return new Task(id, request.title(), request.description(), status, request.userId());
    }

    private Task toTask(Long id, UpdateTaskRequest request) {
        return new Task(id, request.title(), request.description(), request.status(), request.userId());
    }
}
