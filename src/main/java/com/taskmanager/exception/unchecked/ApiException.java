package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Base for unchecked HTTP/business-rule exceptions that do not require caller declarations. */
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
