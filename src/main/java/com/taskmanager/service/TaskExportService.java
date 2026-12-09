package com.taskmanager.service;

import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.exception.checked.TaskExportException;
import com.taskmanager.mapper.TaskMapper;
import com.taskmanager.repository.TaskRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Exports persisted tasks to a JSON file on disk. */
@Service
public class TaskExportService {

    private final TaskRepository tasks;
    private final TaskMapper mapper;
    private final JsonMapper jsonMapper;

    public TaskExportService(TaskRepository tasks, TaskMapper mapper, JsonMapper jsonMapper) {
        this.tasks = tasks;
        this.mapper = mapper;
        this.jsonMapper = jsonMapper;
    }

    /** Checked operation: callers must explicitly handle export failures. */
    @Transactional(readOnly = true)
    public void exportJsonTo(Path destination) throws TaskExportException {
        List<TaskResponse> allTasks = mapper.toResponseList(tasks.findAll());
        try {
            Path parent = destination.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(
                    destination,
                    jsonMapper.writeValueAsString(allTasks),
                    StandardCharsets.UTF_8);
        } catch (IOException | JacksonException ex) {
            throw new TaskExportException("Could not export tasks to " + destination, ex);
        }
    }
}
