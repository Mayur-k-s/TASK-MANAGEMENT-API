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
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskRepository tasks;
    private final UserRepository users;
    private final TaskMapper mapper;
    private final Clock clock;

    public TaskService(TaskRepository tasks, UserRepository users, TaskMapper mapper, Clock clock) {
        this.tasks = tasks;
        this.users = users;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** Filters by optional criteria and applies optional sort ("priority" or "dueDate") in MySQL. */
    @Transactional(readOnly = true)
    public List<TaskResponse> search(
            TaskStatus status, Long userId, TaskPriority priority, Boolean overdue, String sort) {
        validateSort(sort);
        Specification<Task> spec = TaskRepository.withFilters(
                status, userId, priority, overdue, LocalDate.now(clock), sort);
        return mapper.toResponseList(tasks.findAll(spec));
    }

    @Transactional(readOnly = true)
    public TaskResponse getById(Long id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public CreateTaskResponse create(CreateTaskRequest request) {
        validateDueDateNotPast(request.dueDate(), null);
        User owner = findUser(request.userId());
        Task saved = tasks.save(mapper.toEntity(request, owner));
        log.info("Created task id={}", saved.getId());
        return mapper.toCreateResponse(saved);
    }

    @Transactional
    public TaskResponse update(Long id, UpdateTaskRequest request) {
        Task existing = find(id);
        validateDueDateNotPast(request.dueDate(), existing.getDueDate());
        User owner = findUser(request.userId());
        Task saved = tasks.save(mapper.applyUpdate(existing, request, owner));
        return mapper.toResponse(saved);
    }

    /** Applies non-null fields from the PATCH request; rejects completely empty bodies. */
    @Transactional
    public TaskResponse patch(Long id, PatchTaskRequest request) {
        List<String> changedFields = collectChangedFields(request);
        if (changedFields.isEmpty()) {
            throw new BadRequestException("At least one field must be provided");
        }
        Task existing = find(id);
        validateDueDateNotPast(request.dueDate(), existing.getDueDate());
        User owner = request.userId() != null ? findUser(request.userId()) : null;
        Task saved = tasks.save(mapper.applyPatch(existing, request, owner));
        log.info("Patched task id={} fields={}", id, changedFields);
        return mapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        Task existing = find(id);
        tasks.delete(existing);
    }

    private Task find(Long id) {
        return tasks.findById(id).orElseThrow(() -> new ResourceNotFoundException("Task", id));
    }

    private User findUser(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    /** Rejects a past dueDate unless it equals the existing stored date (allowing edits to overdue tasks). */
    private void validateDueDateNotPast(LocalDate dueDate, LocalDate existingDueDate) {
        if (dueDate == null) {
            return;
        }
        if (dueDate.equals(existingDueDate)) {
            return;
        }
        if (dueDate.isBefore(LocalDate.now(clock))) {
            throw new BadRequestException("dueDate must not be in the past");
        }
    }

    private void validateSort(String sort) {
        if (sort == null || sort.isEmpty()) {
            return;
        }
        if (!"priority".equals(sort) && !"dueDate".equals(sort)) {
            throw new BadRequestException("sort must be priority or dueDate");
        }
    }

    private List<String> collectChangedFields(PatchTaskRequest request) {
        List<String> fields = new ArrayList<>();
        if (request.title() != null) {
            fields.add("title");
        }
        if (request.description() != null) {
            fields.add("description");
        }
        if (request.status() != null) {
            fields.add("status");
        }
        if (request.userId() != null) {
            fields.add("userId");
        }
        if (request.dueDate() != null) {
            fields.add("dueDate");
        }
        if (request.priority() != null) {
            fields.add("priority");
        }
        return fields;
    }
}
