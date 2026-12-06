package com.taskmanager.service;

import com.taskmanager.exception.unchecked.ConflictException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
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

    public List<User> getAll() {
        return users.findAll();
    }

     public User getById(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    public User create(User user) {
        checkEmailNotTaken(user.email(), null);
        return users.save(new User(null, user.name().trim(), user.email()));
    }

    public User update(Long id, User user) {
        getById(id); // 404 if missing
        checkEmailNotTaken(user.email(), id);
        return users.save(new User(id, user.name().trim(), user.email()));
    }

    public void delete(Long id) {
        getById(id);
        boolean hasTasks = tasks.findAll().stream().anyMatch(t -> t.userId().equals(id));
        if (hasTasks) {
            throw new ConflictException("User " + id + " still has tasks; delete them first");
        }
        users.deleteById(id);
    }

    private void checkEmailNotTaken(String email, Long ownId) {
        for (User u : users.findAll()) {
            if (u.email().equalsIgnoreCase(email) && !u.id().equals(ownId)) {
                throw new ConflictException("Email " + email + " is already used");
            }
        }
    }
}