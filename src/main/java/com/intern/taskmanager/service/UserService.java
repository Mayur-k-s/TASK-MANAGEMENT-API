package com.intern.taskmanager.service;

import com.intern.taskmanager.exception.ApiException;
import com.intern.taskmanager.model.User;
import com.intern.taskmanager.repository.TaskRepository;
import com.intern.taskmanager.repository.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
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
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User " + id + " not found"));
    }

    public User create(User user) {
        checkEmailNotTaken(user.email(), null);
        return users.save(new User(null, user.name(), user.email()));
    }

    public User update(Long id, User user) {
        getById(id); // 404 if missing
        checkEmailNotTaken(user.email(), id);
        return users.save(new User(id, user.name(), user.email()));
    }

    public void delete(Long id) {
        getById(id);
        boolean hasTasks = tasks.findAll().stream().anyMatch(t -> t.userId().equals(id));
        if (hasTasks) {
            throw new ApiException(HttpStatus.CONFLICT, "User " + id + " still has tasks; delete them first");
        }
        users.deleteById(id);
    }

    private void checkEmailNotTaken(String email, Long ownId) {
        for (User u : users.findAll()) {
            if (u.email().equalsIgnoreCase(email) && !u.id().equals(ownId)) {
                throw new ApiException(HttpStatus.CONFLICT, "Email " + email + " is already used");
            }
        }
    }
}
