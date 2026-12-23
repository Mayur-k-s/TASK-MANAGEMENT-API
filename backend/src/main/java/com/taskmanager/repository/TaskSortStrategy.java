package com.taskmanager.repository;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskSort;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Root;
import java.util.List;

/** Strategy building JPA Order clauses for one TaskSort option. */
public interface TaskSortStrategy {

    TaskSort supportedSort();

    List<Order> buildOrders(Root<Task> root, CriteriaBuilder cb);
}
