package com.taskmanager.service;

import com.taskmanager.dto.request.CreateUserRequest;
import com.taskmanager.dto.request.PatchUserRequest;
import com.taskmanager.dto.request.UpdateUserRequest;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.exception.unchecked.EmailConflictException;
import com.taskmanager.exception.unchecked.UserTaskConflictException;
import com.taskmanager.mapper.UserMapper;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskOwnershipQuery;
import com.taskmanager.repository.UserRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository users;
    private final UserLookup userLookup;
    private final TaskOwnershipQuery taskOwnership;
    private final UserMapper mapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository users,
            UserLookup userLookup,
            TaskOwnershipQuery taskOwnership,
            UserMapper mapper) {
        this(users, userLookup, taskOwnership, mapper, null);
    }

    @Autowired
    public UserService(
            UserRepository users,
            UserLookup userLookup,
            TaskOwnershipQuery taskOwnership,
            UserMapper mapper,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.userLookup = userLookup;
        this.taskOwnership = taskOwnership;
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getAll() {
        return mapper.toResponseList(users.findAll());
    }

    @Transactional(readOnly = true)
    public UserResponse getById(Long id) {
        return mapper.toResponse(userLookup.findOrThrow(id));
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        checkEmailNotTaken(request.email(), null);
        User entity = mapper.toEntity(request);
        if (request.password() != null && !request.password().isBlank() && passwordEncoder != null) {
            entity.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        User saved = users.save(entity);
        return mapper.toResponse(saved);
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request) {
        User existing = userLookup.findOrThrow(id);
        checkEmailNotTaken(request.email(), id);
        User saved = users.save(mapper.applyUpdate(existing, request));
        return mapper.toResponse(saved);
    }

    /** Applies non-null fields from the PATCH request; rejects completely empty bodies. */
    @Transactional
    public UserResponse patch(Long id, PatchUserRequest request) {
        List<String> changedFields = request.requireChangedFields();
        User existing = userLookup.findOrThrow(id);
        if (request.email() != null) {
            checkEmailNotTaken(request.email(), id);
        }
        User saved = users.save(mapper.applyPatch(existing, request));
        log.info("Patched user id={} fields={}", id, changedFields);
        return mapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        User existing = userLookup.findOrThrow(id);
        if (taskOwnership.existsByUserId(id)) {
            throw new UserTaskConflictException(id);
        }
        users.delete(existing);
    }

    private void checkEmailNotTaken(String email, Long ownId) {
        users.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(ownId))
                .ifPresent(existing -> {
                    throw new EmailConflictException(email);
                });
    }
}
