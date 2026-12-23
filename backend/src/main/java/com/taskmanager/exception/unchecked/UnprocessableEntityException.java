package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when an Idempotency-Key is reused with a different request payload (422). */
public class UnprocessableEntityException extends ApiException {

    public UnprocessableEntityException(String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, message);
    }
}
