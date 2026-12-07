package com.taskmanager.service;

import com.taskmanager.dto.request.CreateUserRequest;
import com.taskmanager.dto.request.UpdateUserRequest;
import com.taskmanager.dto.response.CreateUserResponse;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.exception.unchecked.EmailConflictException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.exception.unchecked.UserTaskConflictException;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserRepository users;
    private final TaskRepository tasks;

    public UserService(UserRepository users, TaskRepository tasks) {
        this.users = users;
        this.tasks = tasks;
    }

    public List<UserResponse> getAll() {
        return users.findAll().stream().map(UserResponse::from).toList();
    }

    public UserResponse getById(Long id) {
        return UserResponse.from(find(id));
    }

    public CreateUserResponse create(CreateUserRequest request) {
        checkEmailNotTaken(request.email(), null);
        User saved = users.save(new User(null, request.name().trim(), request.email()));
        return CreateUserResponse.from(saved);
    }

    public UserResponse update(Long id, UpdateUserRequest request) {
        find(id);
        checkEmailNotTaken(request.email(), id);
        User saved = users.save(new User(id, request.name().trim(), request.email()));
        return UserResponse.from(saved);
    }

    public void delete(Long id) {
        find(id);
        boolean hasTasks = tasks.findAll().stream().anyMatch(t -> t.userId().equals(id));
        if (hasTasks) {
            throw new UserTaskConflictException(id);
        }
        users.deleteById(id);
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    private void checkEmailNotTaken(String email, Long ownId) {
        for (User u : users.findAll()) {
            if (u.email().equalsIgnoreCase(email) && !u.id().equals(ownId)) {
                throw new EmailConflictException(email);
            }
        }
    }
}
