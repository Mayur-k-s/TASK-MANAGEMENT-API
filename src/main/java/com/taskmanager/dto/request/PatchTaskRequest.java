package com.taskmanager.dto.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record PatchTaskRequest(
        @Size(max = 100, message = "title must be at most 100 characters")
        @Pattern(regexp = "(?s).*\\S.*", message = "title must not be blank")
        String title,

        @Size(max = 500, message = "description must be at most 500 characters")
        String description,

        TaskStatus status,
        Long userId,

        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate dueDate,

        TaskPriority priority) implements PatchRequest {
}
