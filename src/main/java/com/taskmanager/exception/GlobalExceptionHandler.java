package com.taskmanager.exception;

import com.taskmanager.exception.checked.TaskExportException;
import com.taskmanager.exception.unchecked.ApiException;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.exc.InvalidFormatException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** API exceptions include not-found and domain conflict conditions, plus the base API error. */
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

    /** Malformed JSON, missing body, invalid date, or bad enum value such as "status": "FINISHED". */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof InvalidFormatException ife) {
            if (ife.getTargetType() == LocalDate.class) {
                return ResponseEntity.badRequest().body(Map.of("status", 400,
                        "message", "Invalid date format. Expected yyyy-MM-dd (e.g. 2026-12-20)"));
            }
            if (ife.getTargetType() == TaskStatus.class) {
                return ResponseEntity.badRequest().body(Map.of("status", 400,
                        "message", "Invalid status value. Valid statuses: "
                                + Arrays.toString(TaskStatus.values())));
            }
            if (ife.getTargetType() == TaskPriority.class) {
                return ResponseEntity.badRequest().body(Map.of("status", 400,
                        "message", "Invalid priority value. Valid priorities: "
                                + Arrays.toString(TaskPriority.values())));
            }
        }
        if (ex.getMostSpecificCause() instanceof DateTimeException) {
            return ResponseEntity.badRequest().body(Map.of("status", 400,
                    "message", "Invalid date format. Expected yyyy-MM-dd (e.g. 2026-12-20)"));
        }
        return ResponseEntity.badRequest().body(Map.of("status", 400,
                "message", "Request body is missing, not valid JSON, or has a bad value. Valid statuses: "
                        + Arrays.toString(TaskStatus.values())
                        + ". Valid priorities: " + Arrays.toString(TaskPriority.values())));
    }

    /** Bad query or path value, e.g. /api/tasks?status=FINISHED, ?priority=URGENT, or /api/tasks/abc. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String message = "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'";
        Class<?> requiredType = ex.getRequiredType();
        if (requiredType != null && requiredType.isEnum()) {
            message += ". Valid values: " + Arrays.toString(requiredType.getEnumConstants());
        }
        return ResponseEntity.badRequest().body(Map.of("status", 400, "message", message));
    }

    /** Database unique or foreign-key conflict (e.g. concurrent duplicate emails). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation", ex);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("status", 409, "message", "Request conflicts with existing data"));
    }

    /** Task export failures are handled explicitly before the catch-all. */
    @ExceptionHandler(TaskExportException.class)
    public ResponseEntity<Map<String, Object>> handleTaskExport(TaskExportException ex) {
        log.error("Task export failed", ex);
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