package com.taskmanager.exception.checked;

/** Checked exception raised when tasks cannot be exported to a file. */
public class TaskExportException extends Exception {

    public TaskExportException(String message, Throwable cause) {
        super(message, cause);
    }
}
