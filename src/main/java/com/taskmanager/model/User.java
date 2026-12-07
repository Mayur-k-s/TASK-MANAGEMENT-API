package com.taskmanager.model;

/** A user as stored in data/users.json. */
public record User(Long id, String name, String email) {
}
