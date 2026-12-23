package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when a user cannot be deleted because tasks are still assigned to it. */
public class UserTaskConflictException extends ApiException {

    public UserTaskConflictException(Long userId) {
        super(HttpStatus.CONFLICT, "User " + userId + " still has tasks; delete them first");
    }
}
