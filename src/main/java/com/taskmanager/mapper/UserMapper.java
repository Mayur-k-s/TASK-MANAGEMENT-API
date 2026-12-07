package com.taskmanager.mapper;

import com.taskmanager.dto.request.CreateUserRequest;
import com.taskmanager.dto.request.UpdateUserRequest;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.model.User;
import java.util.List;
import org.springframework.stereotype.Component;

/** Converts between User DTOs (what the API sends/receives) and the stored User model. */
@Component
public class UserMapper {

    /** Request -> new user (no id yet; the repository assigns it). The name is trimmed. */
    public User toEntity(CreateUserRequest request) {
        return new User(null, request.name().trim(), request.email());
    }

    /** Request -> user with the given id (used when replacing an existing user). */
    public User toEntity(Long id, UpdateUserRequest request) {
        return new User(id, request.name().trim(), request.email());
    }

    public UserResponse toResponse(User user) {
        return new UserResponse(user.id(), user.name(), user.email());
    }

    public List<UserResponse> toResponseList(List<User> users) {
        return users.stream().map(this::toResponse).toList();
    }
}
