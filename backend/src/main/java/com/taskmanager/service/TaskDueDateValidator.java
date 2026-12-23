package com.taskmanager.service;

import com.taskmanager.exception.unchecked.BadRequestException;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/** Enforces due-date scheduling rules for task creation and updates. */
@Component
public class TaskDueDateValidator {

    /** Rejects a past dueDate unless it equals the existing stored date on the task. */
    public void validateNotPast(LocalDate dueDate, LocalDate existingDueDate, LocalDate today) {
        if (dueDate == null || dueDate.equals(existingDueDate)) {
            return;
        }
        if (dueDate.isBefore(today)) {
            throw new BadRequestException("dueDate must not be in the past");
        }
    }
}
