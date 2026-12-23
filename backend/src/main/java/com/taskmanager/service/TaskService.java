package com.taskmanager.service;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.request.PatchTaskRequest;
import com.taskmanager.dto.request.UpdateTaskRequest;
import com.taskmanager.dto.response.TaskPageResponse;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.DuplicateTaskException;
import com.taskmanager.exception.unchecked.ForbiddenException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.mapper.TaskMapper;
import com.taskmanager.model.EmailJob;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskSort;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.EmailJobRepository;
import com.taskmanager.repository.TaskRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private static final int DEFAULT_PAGE_LIMIT = 20;
    private static final int MAX_PAGE_LIMIT = 100;

    private final TaskRepository tasks;
    private final UserLookup userLookup;
    private final TaskMapper mapper;
    private final TaskDueDateValidator dueDateValidator;
    private final Clock clock;
    private final CurrentUserProvider currentUserProvider;
    private final EmailJobRepository emailJobs;

    public TaskService(
            TaskRepository tasks,
            UserLookup userLookup,
            TaskMapper mapper,
            TaskDueDateValidator dueDateValidator,
            Clock clock) {
        this(tasks, userLookup, mapper, dueDateValidator, clock, new CurrentUserProvider(), null);
    }

    @Autowired
    public TaskService(
            TaskRepository tasks,
            UserLookup userLookup,
            TaskMapper mapper,
            TaskDueDateValidator dueDateValidator,
            Clock clock,
            CurrentUserProvider currentUserProvider,
            EmailJobRepository emailJobs) {
        this.tasks = tasks;
        this.userLookup = userLookup;
        this.mapper = mapper;
        this.dueDateValidator = dueDateValidator;
        this.clock = clock;
        this.currentUserProvider = currentUserProvider;
        this.emailJobs = emailJobs;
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
    public TaskPageResponse searchPage(
            TaskStatus status,
            Long userId,
            TaskPriority priority,
            Boolean overdue,
            String sort,
            Integer limit,
            String after) {
        TaskSort parsedSort = parseSort(sort);
        int effectiveLimit = resolvePageLimit(limit);
        Long afterId = parseCursor(after);

        LocalDate today = LocalDate.now(clock);
        List<Task> rows = tasks.findPageByFilters(
                status, userId, priority, overdue, today, parsedSort, afterId, effectiveLimit + 1);

        boolean hasMore = rows.size() > effectiveLimit;
        List<Task> pageItems = hasMore ? rows.subList(0, effectiveLimit) : rows;
        String nextCursor = hasMore ? String.valueOf(pageItems.getLast().getId()) : null;

        return new TaskPageResponse(mapper.toResponseList(pageItems, today), nextCursor);
    }

    private static TaskSort parseSort(String sort) {
        try {
            return TaskSort.fromQueryParam(sort);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(ex.getMessage());
        }
    }

    private static int resolvePageLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_PAGE_LIMIT;
        }
        if (limit < 1) {
            throw new BadRequestException("limit must be at least 1");
        }
        return Math.min(limit, MAX_PAGE_LIMIT);
    }

    private static Long parseCursor(String after) {
        if (after == null || after.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(after.trim());
        } catch (NumberFormatException ex) {
            throw new BadRequestException("Invalid cursor");
        }
    }

    @Transactional(readOnly = true)
    public TaskResponse getById(Long id) {
        return mapper.toResponse(findTaskOrThrow(id), LocalDate.now(clock));
    }

    @Transactional
    public TaskResponse create(CreateTaskRequest request) {
        LocalDate today = LocalDate.now(clock);
        dueDateValidator.validateNotPast(request.dueDate(), null, today);
        User owner = userLookup.findOrThrow(request.userId());
        String normalizedTitle = request.title().trim();
        if (tasks.existsByUserIdAndTitleIgnoreCaseAndStatusNot(owner.getId(), normalizedTitle, TaskStatus.DONE)) {
            throw new DuplicateTaskException(normalizedTitle, owner.getId());
        }
        Task saved = tasks.save(mapper.toEntity(request, owner));
        if (emailJobs != null) {
            String subject = "New task assigned: " + saved.getTitle();
            String body = "You have been assigned task #" + saved.getId() + ": " + saved.getTitle();
            emailJobs.save(new EmailJob(saved.getId(), owner.getEmail(), subject, body, Instant.now(clock)));
        }
        log.info("Created task id={}", saved.getId());
        return mapper.toResponse(saved, today);
    }

    @Transactional
    public TaskResponse update(Long id, UpdateTaskRequest request) {
        Task existing = findTaskOrThrow(id);
        requireOwnership(existing);
        LocalDate today = LocalDate.now(clock);
        dueDateValidator.validateNotPast(request.dueDate(), existing.getDueDate(), today);
        User owner = userLookup.findOrThrow(request.userId());
        Task saved = tasks.save(mapper.applyUpdate(existing, request, owner));
        return mapper.toResponse(saved, today);
    }

    /** Applies non-null fields from the PATCH request; rejects completely empty bodies. */
    @Transactional
    public TaskResponse patch(Long id, PatchTaskRequest request) {
        List<String> changedFields = request.requireChangedFields();
        Task existing = findTaskOrThrow(id);
        requireOwnership(existing);
        LocalDate today = LocalDate.now(clock);
        dueDateValidator.validateNotPast(request.dueDate(), existing.getDueDate(), today);
        User owner = request.userId() != null ? userLookup.findOrThrow(request.userId()) : null;
        Task saved = tasks.save(mapper.applyPatch(existing, request, owner));
        log.info("Patched task id={} fields={}", id, changedFields);
        return mapper.toResponse(saved, today);
    }

    @Transactional
    public void delete(Long id) {
        Task existing = findTaskOrThrow(id);
        requireOwnership(existing);
        tasks.delete(existing);
    }

    private void requireOwnership(Task task) {
        currentUserProvider.getCurrentUserId().ifPresent(currentUserId -> {
            if (!task.getUser().getId().equals(currentUserId)) {
                throw new ForbiddenException("You do not have permission to modify this task");
            }
        });
    }

    private Task findTaskOrThrow(Long id) {
        return tasks.findById(id).orElseThrow(() -> new ResourceNotFoundException("Task", id));
    }
}
