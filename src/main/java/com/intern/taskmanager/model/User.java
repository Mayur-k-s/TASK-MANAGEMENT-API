package com.intern.taskmanager.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record User(
        Long id,
        @NotBlank(message = "name is required") String name,
        @NotBlank(message = "email is required") @Email(message = "email is not valid") String email) {
}
