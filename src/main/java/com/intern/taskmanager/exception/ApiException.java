package com.intern.taskmanager.exception;

import org.springframework.http.HttpStatus;

/** One exception for all "business" errors; it carries the HTTP status to return. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
