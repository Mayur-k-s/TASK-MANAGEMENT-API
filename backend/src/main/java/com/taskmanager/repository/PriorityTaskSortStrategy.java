package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskSort;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Root;
import java.util.List;
import org.springframework.stereotype.Component;

/** Orders tasks from highest to lowest TaskPriority rank, breaking ties by id. */
@Component
public class PriorityTaskSortStrategy implements TaskSortStrategy {

    @Override
    public TaskSort supportedSort() {
        return TaskSort.PRIORITY;
    }

    @Override
    public List<Order> buildOrders(Root<Task> root, CriteriaBuilder cb) {
        CriteriaBuilder.Case<Integer> rankCase = cb.selectCase();
        for (TaskPriority value : TaskPriority.values()) {
            rankCase = rankCase.when(cb.equal(root.get(TaskSpecifications.FIELD_PRIORITY), value), value.sortRank());
        }
        Expression<Integer> priorityRank = rankCase.otherwise(Integer.MAX_VALUE);
        return List.of(cb.asc(priorityRank), cb.asc(root.get(TaskSpecifications.FIELD_ID)));
    }
}
