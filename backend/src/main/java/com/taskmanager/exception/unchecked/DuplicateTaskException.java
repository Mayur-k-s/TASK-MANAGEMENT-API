package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when creating a task with a title that already exists for the same user (409). */
public class DuplicateTaskException extends ApiException {

    public DuplicateTaskException(String title, Long userId) {
        super(HttpStatus.CONFLICT, "An active task with title '" + title + "' already exists for user " + userId);
    }
}
