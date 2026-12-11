package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskSort;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Root;
import java.util.List;
import org.springframework.stereotype.Component;

/** Orders tasks by soonest dueDate with null due dates placed last, breaking ties by id. */
@Component
public class DueDateTaskSortStrategy implements TaskSortStrategy {

    @Override
    public TaskSort supportedSort() {
        return TaskSort.DUE_DATE;
    }

    @Override
    public List<Order> buildOrders(Root<Task> root, CriteriaBuilder cb) {
        Expression<Integer> nullsLast = cb.<Integer>selectCase()
                .when(cb.isNull(root.get(TaskSpecifications.FIELD_DUE_DATE)), 1)
                .otherwise(0);
        return List.of(
                cb.asc(nullsLast),
                cb.asc(root.get(TaskSpecifications.FIELD_DUE_DATE)),
                cb.asc(root.get(TaskSpecifications.FIELD_ID)));
    }
}
