package com.taskmanager.dto.response;

import com.taskmanager.model.User;

/** Response returned for user reads and updates. */
public record UserResponse(Long id, String name, String email) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail());
    }
}
