package com.taskmanager.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must be at most 100 characters")
        @Pattern(regexp = "^(?=.*\\p{L}).+$", message = "name must contain at least one letter")
        String name,

        @NotBlank(message = "email is required")
        @Email(message = "email is not valid")
        @Size(max = 254, message = "email must be at most 254 characters")
        String email,

        @Size(min = 4, max = 100, message = "password must be between 4 and 100 characters")
        String password) {

    public CreateUserRequest(String name, String email) {
        this(name, email, null);
    }
}
