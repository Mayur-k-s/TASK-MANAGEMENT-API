package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskSort;
import com.taskmanager.model.TaskStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** Custom Spring Data JPA fragment executing filtered and sorted Task queries with eager owner loading. */
@Repository
public class TaskRepositoryImpl implements TaskRepositoryCustom {

    private final EntityManager em;
    private final TaskSpecifications specifications;
    private final Map<TaskSort, TaskSortStrategy> sortStrategies;

    public TaskRepositoryImpl(
            EntityManager em,
            TaskSpecifications specifications,
            List<TaskSortStrategy> strategies) {
        this.em = em;
        this.specifications = specifications;
        Map<TaskSort, TaskSortStrategy> bySort = new EnumMap<>(TaskSort.class);
        for (TaskSortStrategy strategy : strategies) {
            bySort.put(strategy.supportedSort(), strategy);
        }
        if (!bySort.keySet().containsAll(EnumSet.allOf(TaskSort.class))) {
            throw new IllegalStateException("Missing sort strategy for one or more TaskSort values");
        }
        this.sortStrategies = Map.copyOf(bySort);
    }

    @Override
    public List<Task> findByFilters(
            TaskStatus status,
            Long userId,
            TaskPriority priority,
            Boolean overdue,
            LocalDate today,
            TaskSort sort) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Task> cq = cb.createQuery(Task.class);
        Root<Task> root = cq.from(Task.class);
        root.fetch(TaskSpecifications.FIELD_USER, JoinType.INNER);
        Specification<Task> spec = specifications.withFilters(
                status, userId, priority, overdue, today);
        cq.where(spec.toPredicate(root, cq, cb));
        cq.orderBy(buildOrders(root, cb, sort));
        return em.createQuery(cq).getResultList();
    }

    @Override
    public List<Task> findPageByFilters(
            TaskStatus status,
            Long userId,
            TaskPriority priority,
            Boolean overdue,
            LocalDate today,
            TaskSort sort,
            Long afterId,
            int fetchLimit) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Task> cq = cb.createQuery(Task.class);
        Root<Task> root = cq.from(Task.class);
        root.fetch(TaskSpecifications.FIELD_USER, JoinType.INNER);
        Specification<Task> spec = specifications.withFilters(
                status, userId, priority, overdue, today);
        Predicate basePredicate = spec.toPredicate(root, cq, cb);
        if (afterId != null) {
            Predicate cursorPredicate = cb.lessThan(root.get(TaskSpecifications.FIELD_ID), afterId);
            basePredicate = basePredicate != null ? cb.and(basePredicate, cursorPredicate) : cursorPredicate;
        }
        if (basePredicate != null) {
            cq.where(basePredicate);
        }
        cq.orderBy(buildPageOrders(root, cb, sort));
        return em.createQuery(cq).setMaxResults(fetchLimit).getResultList();
    }

    private List<Order> buildOrders(Root<Task> root, CriteriaBuilder cb, TaskSort sort) {
        if (sort == null) {
            return List.of(cb.asc(root.get(TaskSpecifications.FIELD_ID)));
        }
        return sortStrategies.get(sort).buildOrders(root, cb);
    }

    private List<Order> buildPageOrders(Root<Task> root, CriteriaBuilder cb, TaskSort sort) {
        if (sort == null) {
            return List.of(cb.desc(root.get(TaskSpecifications.FIELD_ID)));
        }
        return sortStrategies.get(sort).buildOrders(root, cb);
    }
}
