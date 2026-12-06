package com.taskmanager.exception;

import com.taskmanager.exception.checked.DataStorageException;
import com.taskmanager.exception.unchecked.ApiException;
import com.taskmanager.model.TaskStatus;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Our own rule errors: ResourceNotFoundException (404), ConflictException (409), ApiException. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> handleApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(Map.of("status", ex.getStatus().value(), "message", ex.getMessage()));
    }

    /** @Valid failed: one entry per field (several messages for a field are joined with "; "). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> errors.merge(e.getField(), e.getDefaultMessage(), (a, b) -> a + "; " + b));
        return ResponseEntity.badRequest()
                .body(Map.of("status", 400, "message", "Validation failed", "errors", errors));
    }

    /** Malformed JSON, missing body, or a bad enum value such as "status": "FINISHED". */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(Map.of("status", 400,
                "message", "Request body is missing, not valid JSON, or has a bad value. Valid statuses: "
                        + Arrays.toString(TaskStatus.values())));
    }

    /** Bad query or path value, e.g. /api/tasks?status=FINISHED or /api/tasks/abc. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(Map.of("status", 400,
                "message", "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'"));
    }

    /** Checked file-storage failures are handled explicitly before the catch-all. */
    @ExceptionHandler(DataStorageException.class)
    public ResponseEntity<Map<String, Object>> handleDataStorage(DataStorageException ex) {
        log.error("Data export failed", ex);
        return ResponseEntity.status(500).body(Map.of(
                "status", 500,
                "message", ex.getMessage()));
    }

    /** Catch-all. Spring's own errors (unknown URL, wrong method) keep their status; anything else is a 500. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleOther(Exception ex) {
        if (ex instanceof ErrorResponse er) {
            int code = er.getStatusCode().value();
            String detail = Objects.requireNonNullElse(er.getBody().getDetail(), "Request failed");
            return ResponseEntity.status(code).body(Map.of("status", code, "message", detail));
        }
        log.error("Unexpected error", ex);
        return ResponseEntity.status(500)
                .body(Map.of("status", 500, "message", "Something went wrong on the server"));
    }
}