package com.taskmanager.dto.response;

/** Response returned for user reads and updates. */
public record UserResponse(Long id, String name, String email) {
}
