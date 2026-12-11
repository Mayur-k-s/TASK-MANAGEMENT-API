package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/** Builds dynamic JPA filter Specifications for Task queries. */
@Component
public class TaskSpecifications {

    static final String FIELD_ID = "id";
    static final String FIELD_STATUS = "status";
    static final String FIELD_USER = "user";
    static final String FIELD_PRIORITY = "priority";
    static final String FIELD_DUE_DATE = "dueDate";

    public Specification<Task> withFilters(
            TaskStatus status,
            Long userId,
            TaskPriority priority,
            Boolean overdue,
            LocalDate today) {
        return (root, query, cb) -> {
            List<Predicate> predicates = buildPredicates(root, cb, status, userId, priority, overdue, today);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private List<Predicate> buildPredicates(
            Root<Task> root,
            CriteriaBuilder cb,
            TaskStatus status,
            Long userId,
            TaskPriority priority,
            Boolean overdue,
            LocalDate today) {
        List<Predicate> predicates = new ArrayList<>();
        addIfPresent(predicates, status, () -> cb.equal(root.get(FIELD_STATUS), status));
        addIfPresent(predicates, userId, () -> cb.equal(root.get(FIELD_USER).get(FIELD_ID), userId));
        addIfPresent(predicates, priority, () -> cb.equal(root.get(FIELD_PRIORITY), priority));
        addIfPresent(predicates, overdue, () -> overduePredicate(root, cb, overdue, today));
        return predicates;
    }

    private static void addIfPresent(List<Predicate> predicates, Object value, Supplier<Predicate> builder) {
        if (value != null) {
            predicates.add(builder.get());
        }
    }

    // Mirrors Task.isOverdue(today) at the SQL level.
    private static Predicate overduePredicate(
            Root<Task> root, CriteriaBuilder cb, boolean overdue, LocalDate today) {
        if (overdue) {
            return cb.and(
                    cb.isNotNull(root.get(FIELD_DUE_DATE)),
                    cb.lessThan(root.get(FIELD_DUE_DATE), today),
                    cb.notEqual(root.get(FIELD_STATUS), TaskStatus.DONE));
        }
        return cb.or(
                cb.isNull(root.get(FIELD_DUE_DATE)),
                cb.greaterThanOrEqualTo(root.get(FIELD_DUE_DATE), today),
                cb.equal(root.get(FIELD_STATUS), TaskStatus.DONE));
    }
}
