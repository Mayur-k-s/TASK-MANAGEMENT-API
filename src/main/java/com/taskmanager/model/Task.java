package com.taskmanager.model;

/** A task as stored in data/tasks.json. userId links it to its owner: many tasks -> one user. */
public record Task(Long id, String title, String description, TaskStatus status, Long userId) {
}
