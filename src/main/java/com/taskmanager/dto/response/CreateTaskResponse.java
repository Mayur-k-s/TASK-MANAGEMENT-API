package com.taskmanager.dto.response;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import java.time.LocalDate;

public record CreateTaskResponse(
        Long id,
        String title,
        String description,
        TaskStatus status,
        Long userId,
        LocalDate dueDate,
        TaskPriority priority,
        boolean overdue) {

    public static CreateTaskResponse from(Task task, TaskPriority priority, boolean overdue) {
        return new CreateTaskResponse(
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
