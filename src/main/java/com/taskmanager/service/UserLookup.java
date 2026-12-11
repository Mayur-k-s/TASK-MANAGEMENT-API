package com.taskmanager.service;

import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.model.User;
import com.taskmanager.repository.UserRepository;
import org.springframework.stereotype.Service;

/** Shared user lookup helper avoiding duplicate not-found logic across services. */
@Service
public class UserLookup {

    private final UserRepository users;

    public UserLookup(UserRepository users) {
        this.users = users;
    }

    public User findOrThrow(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }
}
