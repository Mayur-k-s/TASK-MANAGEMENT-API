package com.taskmanager.dto.request;

import com.taskmanager.model.TaskStatus;
import jakarta.validation.constraints.Size;

public record PatchTaskRequest(
        @Size(max = 100, message = "title must be at most 100 characters")
        String title,

        @Size(max = 500, message = "description must be at most 500 characters")
        String description,

        TaskStatus status,
        Long userId) {
}
