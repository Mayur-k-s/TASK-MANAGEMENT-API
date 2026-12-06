package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when a request clashes with existing data, e.g. duplicate email (HTTP 409). */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
