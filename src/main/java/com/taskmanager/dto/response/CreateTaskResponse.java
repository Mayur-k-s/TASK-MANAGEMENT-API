package com.taskmanager.dto.response;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskStatus;

public record CreateTaskResponse(
        Long id,
        String title,
        String description,
        TaskStatus status,
        Long userId) {

    public static CreateTaskResponse from(Task task) {
        return new CreateTaskResponse(
                task.id(),
                task.title(),
                task.description(),
                task.status(),
                task.userId());
    }
}
