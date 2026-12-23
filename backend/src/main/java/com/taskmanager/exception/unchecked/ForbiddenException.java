package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when an authenticated user attempts to modify or delete another user's resource (403). */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }
}
