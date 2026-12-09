package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TaskRepository extends JpaRepository<Task, Long>, JpaSpecificationExecutor<Task> {

    boolean existsByUserId(Long userId);

    @Override
    @EntityGraph(attributePaths = "user")
    List<Task> findAll();

    @Override
    @EntityGraph(attributePaths = "user")
    List<Task> findAll(Specification<Task> spec);

    @Override
    @EntityGraph(attributePaths = "user")
    Optional<Task> findById(Long id);

    /** Builds a database-side filter and sort specification matching the /api/tasks query parameters. */
    static Specification<Task> withFilters(
            TaskStatus status,
            Long userId,
            TaskPriority priority,
            Boolean overdue,
            LocalDate today,
            String sort) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (userId != null) {
                predicates.add(cb.equal(root.get("user").get("id"), userId));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (overdue != null) {
                if (overdue) {
                    predicates.add(cb.isNotNull(root.get("dueDate")));
                    predicates.add(cb.lessThan(root.get("dueDate"), today));
                    predicates.add(cb.notEqual(root.get("status"), TaskStatus.DONE));
                } else {
                    predicates.add(cb.or(
                            cb.isNull(root.get("dueDate")),
                            cb.greaterThanOrEqualTo(root.get("dueDate"), today),
                            cb.equal(root.get("status"), TaskStatus.DONE)));
                }
            }

            if (query != null
                    && query.getResultType() != Long.class
                    && query.getResultType() != long.class) {
                if ("priority".equals(sort)) {
                    Expression<Integer> priorityRank = cb.<Integer>selectCase()
                            .when(cb.equal(root.get("priority"), TaskPriority.HIGH), 1)
                            .when(cb.equal(root.get("priority"), TaskPriority.MEDIUM), 2)
                            .when(cb.equal(root.get("priority"), TaskPriority.LOW), 3)
                            .otherwise(4);
                    query.orderBy(cb.asc(priorityRank), cb.asc(root.get("id")));
                } else if ("dueDate".equals(sort)) {
                    Expression<Integer> nullsLast = cb.<Integer>selectCase()
                            .when(cb.isNull(root.get("dueDate")), 1)
                            .otherwise(0);
                    query.orderBy(
                            cb.asc(nullsLast),
                            cb.asc(root.get("dueDate")),
                            cb.asc(root.get("id")));
                } else {
                    query.orderBy(cb.asc(root.get("id")));
                }
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
