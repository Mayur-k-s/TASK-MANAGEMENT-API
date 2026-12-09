package com.taskmanager.dto.response;

import com.taskmanager.model.User;

public record CreateUserResponse(Long id, String name, String email) {

    public static CreateUserResponse from(User user) {
        return new CreateUserResponse(user.getId(), user.getName(), user.getEmail());
    }
}
