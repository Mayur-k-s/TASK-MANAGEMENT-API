package com.taskmanager.dto.response;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskStatus;

/** Response returned for task reads and updates. */
public record TaskResponse(
        Long id,
        String title,
        String description,
        TaskStatus status,
        Long userId) {

    public static TaskResponse from(Task task) {
        return new TaskResponse(
                task.id(),
                task.title(),
                task.description(),
                task.status(),
                task.userId());
    }
}
