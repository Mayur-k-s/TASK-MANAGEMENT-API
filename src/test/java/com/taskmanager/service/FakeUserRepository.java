package com.taskmanager.service;

import com.taskmanager.model.User;
import com.taskmanager.repository.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** In-memory stand-in for UserRepository, so tests never touch the real data/ files. */
class FakeUserRepository extends UserRepository {

    private final List<User> store = new ArrayList<>();
    private long nextId = 1;

    @Override
    public List<User> findAll() {
        return new ArrayList<>(store);
    }

    @Override
    public Optional<User> findById(Long id) {
        return store.stream().filter(u -> u.id().equals(id)).findFirst();
    }

    @Override
    public User save(User user) {
        User saved = user.id() == null ? new User(nextId++, user.name(), user.email()) : user;
        store.removeIf(u -> u.id().equals(saved.id()));
        store.add(saved);
        return saved;
    }

    @Override
    public void deleteById(Long id) {
        store.removeIf(u -> u.id().equals(id));
    }
}
