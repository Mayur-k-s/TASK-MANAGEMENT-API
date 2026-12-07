package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when an email address is already assigned to another user. */
public class EmailConflictException extends ApiException {

    public EmailConflictException(String email) {
        super(HttpStatus.CONFLICT, "Email " + email + " is already used");
    }
}
