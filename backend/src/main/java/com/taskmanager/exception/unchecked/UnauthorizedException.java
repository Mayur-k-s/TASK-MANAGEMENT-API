package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when authentication credentials are missing or invalid (401). */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }
}
