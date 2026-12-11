package com.taskmanager.dto.response;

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
}
