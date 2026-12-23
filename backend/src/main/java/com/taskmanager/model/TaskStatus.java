package com.taskmanager.model;

@EnumLabel(singular = "status", plural = "statuses")
public enum TaskStatus {
    TODO, IN_PROGRESS, DONE;

    public static TaskStatus orDefault(TaskStatus status) {
        return status == null ? TODO : status;
    }
}
