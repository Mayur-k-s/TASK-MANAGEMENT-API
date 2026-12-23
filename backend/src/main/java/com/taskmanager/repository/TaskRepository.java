package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskRepository extends
        JpaRepository<Task, Long>,
        TaskRepositoryCustom,
        TaskOwnershipQuery {

    @Override
    @EntityGraph(attributePaths = "user")
    Optional<Task> findById(Long id);

    boolean existsByUserIdAndTitleIgnoreCaseAndStatusNot(Long userId, String title, TaskStatus status);
}
