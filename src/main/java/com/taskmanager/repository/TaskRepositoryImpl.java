package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskSort;
import com.taskmanager.model.TaskStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** Custom Spring Data JPA fragment executing filtered and sorted Task queries with eager owner loading. */
@Repository
public class TaskRepositoryImpl implements TaskRepositoryCustom {

    private final EntityManager em;
    private final TaskSpecifications specifications;

    public TaskRepositoryImpl(EntityManager em, TaskSpecifications specifications) {
        this.em = em;
        this.specifications = specifications;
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
                status, userId, priority, overdue, today, sort);
        cq.where(spec.toPredicate(root, cq, cb));
        return em.createQuery(cq).getResultList();
    }
}
