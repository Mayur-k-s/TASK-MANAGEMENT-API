package com.taskmanager.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PatchUserRequest(
        @Size(max = 100, message = "name must be at most 100 characters")
        @Pattern(regexp = "^(?=.*\\p{L}).+$", message = "name must contain at least one letter")
        String name,

        @Email(message = "email is not valid")
        @Pattern(regexp = ".*\\S.*", message = "email is not valid")
        @Size(max = 254, message = "email must be at most 254 characters")
        String email) implements PatchRequest {
}
