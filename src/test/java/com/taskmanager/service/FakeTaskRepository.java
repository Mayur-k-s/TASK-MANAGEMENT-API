package com.taskmanager.service;

import com.taskmanager.model.Task;
import com.taskmanager.repository.TaskRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** In-memory stand-in for TaskRepository, so tests never touch the real data/ files. */
class FakeTaskRepository extends TaskRepository {

    private final List<Task> store = new ArrayList<>();
    private long nextId = 1;

    @Override
    public List<Task> findAll() {
        return new ArrayList<>(store);
    }

    @Override
    public Optional<Task> findById(Long id) {
        return store.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    @Override
    public Task save(Task task) {
        Task saved = task.id() == null
                ? new Task(nextId++, task.title(), task.description(), task.status(), task.userId())
                : task;
        store.removeIf(t -> t.id().equals(saved.id()));
        store.add(saved);
        return saved;
    }

    @Override
    public void deleteById(Long id) {
        store.removeIf(t -> t.id().equals(id));
    }
}
