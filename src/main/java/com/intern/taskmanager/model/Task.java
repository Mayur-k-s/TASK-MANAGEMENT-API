package com.intern.taskmanager.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** userId links each task to its owner: many tasks -> one user. */
public record Task(
        Long id,
        @NotBlank(message = "title is required") String title,
        String description,
        TaskStatus status,
        @NotNull(message = "userId is required") Long userId) {
}
