package com.taskmanager.mapper;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.request.UpdateTaskRequest;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskStatus;
import java.util.List;
import org.springframework.stereotype.Component;

/** Converts between Task DTOs (what the API sends/receives) and the stored Task model. */
@Component
public class TaskMapper {

    /** Request -> new task (no id yet; the repository assigns it). A missing status becomes TODO. */
    public Task toEntity(CreateTaskRequest request) {
        TaskStatus status = request.status() == null ? TaskStatus.TODO : request.status();
        return new Task(null, request.title(), request.description(), status, request.userId());
    }

    /** Request -> task with the given id (used when replacing an existing task). */
    public Task toEntity(Long id, UpdateTaskRequest request) {
        return new Task(id, request.title(), request.description(), request.status(), request.userId());
    }

    public TaskResponse toResponse(Task task) {
        return new TaskResponse(task.id(), task.title(), task.description(), task.status(), task.userId());
    }

    public List<TaskResponse> toResponseList(List<Task> tasks) {
        return tasks.stream().map(this::toResponse).toList();
    }
}
