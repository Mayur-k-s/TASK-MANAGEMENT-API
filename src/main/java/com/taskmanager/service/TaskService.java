package com.taskmanager.service;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.request.PatchTaskRequest;
import com.taskmanager.dto.request.UpdateTaskRequest;
import com.taskmanager.dto.response.CreateTaskResponse;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.mapper.TaskMapper;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskSort;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskRepository tasks;
    private final UserLookup userLookup;
    private final TaskMapper mapper;
    private final TaskDueDateValidator dueDateValidator;
    private final Clock clock;

    public TaskService(
            TaskRepository tasks,
            UserLookup userLookup,
            TaskMapper mapper,
            TaskDueDateValidator dueDateValidator,
            Clock clock) {
        this.tasks = tasks;
        this.userLookup = userLookup;
        this.mapper = mapper;
        this.dueDateValidator = dueDateValidator;
        this.clock = clock;
    }

    /** Filters by optional criteria and applies optional sort ("priority" or "dueDate") in MySQL. */
    @Transactional(readOnly = true)
    public List<TaskResponse> search(
            TaskStatus status, Long userId, TaskPriority priority, Boolean overdue, String sort) {
        TaskSort parsedSort;
        try {
            parsedSort = TaskSort.fromQueryParam(sort);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(ex.getMessage());
        }
        LocalDate today = LocalDate.now(clock);
        List<Task> matching = tasks.findByFilters(status, userId, priority, overdue, today, parsedSort);
        return mapper.toResponseList(matching, today);
    }

    @Transactional(readOnly = true)
    public TaskResponse getById(Long id) {
        return mapper.toResponse(find(id), LocalDate.now(clock));
    }

    @Transactional
    public CreateTaskResponse create(CreateTaskRequest request) {
        LocalDate today = LocalDate.now(clock);
        dueDateValidator.validateNotPast(request.dueDate(), null, today);
        User owner = userLookup.findOrThrow(request.userId());
        Task saved = tasks.save(mapper.toEntity(request, owner));
        log.info("Created task id={}", saved.getId());
        return mapper.toCreateResponse(saved, today);
    }

    @Transactional
    public TaskResponse update(Long id, UpdateTaskRequest request) {
        Task existing = find(id);
        LocalDate today = LocalDate.now(clock);
        dueDateValidator.validateNotPast(request.dueDate(), existing.getDueDate(), today);
        User owner = userLookup.findOrThrow(request.userId());
        Task saved = tasks.save(mapper.applyUpdate(existing, request, owner));
        return mapper.toResponse(saved, today);
    }

    /** Applies non-null fields from the PATCH request; rejects completely empty bodies. */
    @Transactional
    public TaskResponse patch(Long id, PatchTaskRequest request) {
        List<String> changedFields = request.changedFields();
        if (changedFields.isEmpty()) {
            throw new BadRequestException("At least one field must be provided");
        }
        Task existing = find(id);
        LocalDate today = LocalDate.now(clock);
        dueDateValidator.validateNotPast(request.dueDate(), existing.getDueDate(), today);
        User owner = request.userId() != null ? userLookup.findOrThrow(request.userId()) : null;
        Task saved = tasks.save(mapper.applyPatch(existing, request, owner));
        log.info("Patched task id={} fields={}", id, changedFields);
        return mapper.toResponse(saved, today);
    }

    @Transactional
    public void delete(Long id) {
        Task existing = find(id);
        tasks.delete(existing);
    }

    private Task find(Long id) {
        return tasks.findById(id).orElseThrow(() -> new ResourceNotFoundException("Task", id));
    }
}
