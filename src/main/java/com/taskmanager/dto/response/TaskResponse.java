package com.taskmanager.dto.response;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import java.time.LocalDate;

/** Response returned for task reads and updates. */
public record TaskResponse(
        Long id,
        String title,
        String description,
        TaskStatus status,
        Long userId,
        LocalDate dueDate,
        TaskPriority priority,
        boolean overdue) {

    public static TaskResponse from(Task task, TaskPriority priority, boolean overdue) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getUser().getId(),
                task.getDueDate(),
                priority,
                overdue);
    }
}
