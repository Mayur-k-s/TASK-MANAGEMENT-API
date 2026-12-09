package com.taskmanager.dto.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateTaskRequest(
        @NotBlank(message = "title is required")
        @Size(max = 100, message = "title must be at most 100 characters")
        String title,

        @Size(max = 500, message = "description must be at most 500 characters")
        String description,

        TaskStatus status,

        @NotNull(message = "userId is required")
        Long userId,

        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate dueDate,

        TaskPriority priority) {
}
