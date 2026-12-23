package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskSort;
import com.taskmanager.model.TaskStatus;
import java.time.LocalDate;
import java.util.List;

/** Domain-oriented task search contract hiding JPA Criteria mechanics from services. */
public interface TaskRepositoryCustom {

    List<Task> findByFilters(
            TaskStatus status,
            Long userId,
            TaskPriority priority,
            Boolean overdue,
            LocalDate today,
            TaskSort sort);

    List<Task> findPageByFilters(
            TaskStatus status,
            Long userId,
            TaskPriority priority,
            Boolean overdue,
            LocalDate today,
            TaskSort sort,
            Long afterId,
            int fetchLimit);
}
