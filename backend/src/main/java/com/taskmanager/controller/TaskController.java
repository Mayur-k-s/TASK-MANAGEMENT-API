package com.taskmanager.controller;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.request.PatchTaskRequest;
import com.taskmanager.dto.request.UpdateTaskRequest;
import com.taskmanager.dto.response.TaskPageResponse;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.service.IdempotencyService;
import com.taskmanager.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Exposes REST endpoints under /api/tasks for task CRUD, search filtering, and cursor pagination. */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;
    private final IdempotencyService idempotencyService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
        this.idempotencyService = null;
    }

    @Autowired
    public TaskController(TaskService taskService, ObjectProvider<IdempotencyService> idempotencyService) {
        this.taskService = taskService;
        this.idempotencyService = idempotencyService.getIfAvailable();
    }

    @GetMapping
    public TaskPageResponse search(@RequestParam(required = false) TaskStatus status,
                                   @RequestParam(required = false) Long userId,
                                   @RequestParam(required = false) TaskPriority priority,
                                   @RequestParam(required = false) Boolean overdue,
                                   @RequestParam(required = false) String sort,
                                   @RequestParam(required = false) Integer limit,
                                   @RequestParam(required = false) String after) {
        return taskService.searchPage(status, userId, priority, overdue, sort, limit, after);
    }

    @GetMapping("/{id}")
    public TaskResponse getById(@PathVariable Long id) {
        return taskService.getById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateTaskRequest request) {
        if (idempotencyKey != null && !idempotencyKey.isBlank() && idempotencyService != null) {
            return idempotencyService.execute(idempotencyKey.trim(), request, () -> taskService.create(request));
        }
        return taskService.create(request);
    }

    @PutMapping("/{id}")
    public TaskResponse update(@PathVariable Long id, @Valid @RequestBody UpdateTaskRequest request) {
        return taskService.update(id, request);
    }

    @PatchMapping("/{id}")
    public TaskResponse patch(@PathVariable Long id, @Valid @RequestBody PatchTaskRequest request) {
        return taskService.patch(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        taskService.delete(id);
    }
}
