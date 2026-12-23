package com.taskmanager.exception.unchecked;

import org.springframework.http.HttpStatus;

/** Thrown when a user or task id does not exist (HTTP 404). */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String resource, Long id) {
        super(HttpStatus.NOT_FOUND, resource + " " + id + " not found");
    }
}
