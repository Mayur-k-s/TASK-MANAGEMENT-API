package com.taskmanager.controller;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.service.TaskService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {
// Field injection: Spring sets this private field directly after creating the object.
// Short, but the field can't be final and the class can't be built without Spring. Constructor injection preferred.
    @Autowired
    private TaskService service;   // Spring fills this directly, after the object is created

    public TaskController() {
        // optional demo: the field is still empty here
        System.out.println("TaskController constructor, service = " + service);   // prints null
    }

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