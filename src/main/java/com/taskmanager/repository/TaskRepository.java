package com.taskmanager.repository;

import com.taskmanager.exception.checked.DataStorageException;
import com.taskmanager.model.Task;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class TaskRepository {

    private static final File FILE = new File("data/tasks.json");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final List<Task> tasks = new ArrayList<>();
    private long nextId = 1;

    public TaskRepository() {
        if (FILE.exists() && FILE.length() > 0) {
            tasks.addAll(MAPPER.readValue(FILE, new TypeReference<List<Task>>() {}));
            for (Task t : tasks) {
                nextId = Math.max(nextId, t.id() + 1);
            }
        }
    }

    public synchronized List<Task> findAll() {
        return new ArrayList<>(tasks);
    }

    public synchronized Optional<Task> findById(Long id) {
        return tasks.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    /** Creates the task if id is null, otherwise replaces the existing one. */
    public synchronized Task save(Task task) {
        Task saved = task.id() == null
                ? new Task(nextId++, task.title(), task.description(), task.status(), task.userId())
                : task;
        boolean replaced = false;
        for (int i = 0; i < tasks.size(); i++) {
            if (tasks.get(i).id().equals(saved.id())) {
                tasks.set(i, saved);
                replaced = true;
            }
        }
        if (!replaced) {
            tasks.add(saved);
        }
        writeFile();
        return saved;
    }

    public synchronized void deleteById(Long id) {
        tasks.removeIf(t -> t.id().equals(id));
        writeFile();
    }

    private void writeFile() {
        FILE.getParentFile().mkdirs();
        MAPPER.writeValue(FILE, tasks);
    }

    /** Checked operation: callers must explicitly handle export failures. */
    public synchronized void exportJsonTo(Path destination) throws DataStorageException {
        try {
            Files.createDirectories(destination.toAbsolutePath().getParent());
            Files.writeString(destination, MAPPER.writeValueAsString(new ArrayList<>(tasks)),
                    StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new DataStorageException("Could not export tasks to " + destination, ex);
        }
    }
}
