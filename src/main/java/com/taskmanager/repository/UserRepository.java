package com.taskmanager.repository;

import com.taskmanager.model.User;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class UserRepository {

    private static final File FILE = new File("data/users.json");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final List<User> users = new ArrayList<>();
    private long nextId = 1;

    public UserRepository() {
        System.out.println(">>> UserRepository created");
        if (FILE.exists() && FILE.length() > 0) {
            users.addAll(MAPPER.readValue(FILE, new TypeReference<List<User>>() {}));
            for (User u : users) {
                nextId = Math.max(nextId, u.id() + 1);
            }
        }
    }

    public synchronized List<User> findAll() {
        return new ArrayList<>(users);
    }

    public synchronized Optional<User> findById(Long id) {
        return users.stream().filter(u -> u.id().equals(id)).findFirst();
    }

    /** Creates the user if id is null, otherwise replaces the existing one. */
    public synchronized User save(User user) {
        User saved = user.id() == null ? new User(nextId++, user.name(), user.email()) : user;
        boolean replaced = false;
        for (int i = 0; i < users.size(); i++) {
            if (users.get(i).id().equals(saved.id())) {
                users.set(i, saved);
                replaced = true;
            }
        }
        if (!replaced) {
            users.add(saved);
        }
        writeFile();
        return saved;
    }

    public synchronized void deleteById(Long id) {
        users.removeIf(u -> u.id().equals(id));
        writeFile();
    }

    private void writeFile() {
        FILE.getParentFile().mkdirs();
        MAPPER.writeValue(FILE, users);
    }
}
