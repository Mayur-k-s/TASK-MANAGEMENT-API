package com.intern.taskmanager.controller;

import com.intern.taskmanager.model.Task;
import com.intern.taskmanager.model.TaskStatus;
import com.intern.taskmanager.service.TaskService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService service;

    public TaskController(TaskService service) {
        this.service = service;
    }

    // GET /api/tasks              -> all tasks
    // GET /api/tasks?status=DONE  -> filter by status
    // GET /api/tasks?userId=1     -> filter by user (can combine both)
    @GetMapping
    public List<Task> search(@RequestParam(required = false) TaskStatus status,
                             @RequestParam(required = false) Long userId) {
        return service.search(status, userId);
    }

    @GetMapping("/{id}")
    public Task getById(@PathVariable Long id) {
        return service.getById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Task create(@Valid @RequestBody Task task) {
        return service.create(task);
    }

    @PutMapping("/{id}")
    public Task update(@PathVariable Long id, @Valid @RequestBody Task task) {
        return service.update(id, task);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
