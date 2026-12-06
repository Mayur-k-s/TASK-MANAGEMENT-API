package com.taskmanager.exception.checked;

/** Checked exception for recoverable file-storage operations, such as exporting data. */
public class DataStorageException extends Exception {

    public DataStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
