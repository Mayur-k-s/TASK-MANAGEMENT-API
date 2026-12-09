package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when a request breaks a domain/validation rule not caught by field annotations (HTTP 400). */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
