package com.taskmanager.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** userId links each task to its owner: many tasks -> one user. */
public record Task(
        Long id,

        @NotBlank(message = "title is required")
        @Size(max = 100, message = "title must be at most 100 characters")
        String title,

        @Size(max = 500, message = "description must be at most 500 characters")
        String description,

        TaskStatus status,

        @NotNull(message = "userId is required")
        Long userId) {
}