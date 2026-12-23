package com.taskmanager.repository;

/** Read-only query slice checking whether a user still owns any tasks. */
public interface TaskOwnershipQuery {

    boolean existsByUserId(Long userId);
}
