package com.taskmanager.service;

import com.taskmanager.dto.request.CreateUserRequest;
import com.taskmanager.dto.request.PatchUserRequest;
import com.taskmanager.dto.request.UpdateUserRequest;
import com.taskmanager.dto.response.CreateUserResponse;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.EmailConflictException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.exception.unchecked.UserTaskConflictException;
import com.taskmanager.mapper.UserMapper;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.repository.UserRepository;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository users;
    private final TaskRepository tasks;
    private final UserMapper mapper;

    public UserService(UserRepository users, TaskRepository tasks, UserMapper mapper) {
        this.users = users;
        this.tasks = tasks;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getAll() {
        return mapper.toResponseList(users.findAll());
    }

    @Transactional(readOnly = true)
    public UserResponse getById(Long id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public CreateUserResponse create(CreateUserRequest request) {
        checkEmailNotTaken(request.email(), null);
        User saved = users.save(mapper.toEntity(request));
        return mapper.toCreateResponse(saved);
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request) {
        User existing = find(id);
        checkEmailNotTaken(request.email(), id);
        User saved = users.save(mapper.applyUpdate(existing, request));
        return mapper.toResponse(saved);
    }

    /** Applies non-null fields from the PATCH request; rejects completely empty bodies. */
    @Transactional
    public UserResponse patch(Long id, PatchUserRequest request) {
        List<String> changedFields = collectChangedFields(request);
        if (changedFields.isEmpty()) {
            throw new BadRequestException("At least one field must be provided");
        }
        User existing = find(id);
        if (request.email() != null) {
            checkEmailNotTaken(request.email(), id);
        }
        User saved = users.save(mapper.applyPatch(existing, request));
        log.info("Patched user id={} fields={}", id, changedFields);
        return mapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        User existing = find(id);
        if (tasks.existsByUserId(id)) {
            throw new UserTaskConflictException(id);
        }
        users.delete(existing);
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    private List<String> collectChangedFields(PatchUserRequest request) {
        List<String> fields = new ArrayList<>();
        if (request.name() != null) {
            fields.add("name");
        }
        if (request.email() != null) {
            fields.add("email");
        }
        return fields;
    }

    private void checkEmailNotTaken(String email, Long ownId) {
        users.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(ownId))
                .ifPresent(existing -> {
                    throw new EmailConflictException(email);
                });
    }
}
