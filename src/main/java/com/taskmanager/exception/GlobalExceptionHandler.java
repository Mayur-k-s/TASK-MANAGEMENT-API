package com.taskmanager.exception;

import com.taskmanager.exception.unchecked.ApiException;
import com.taskmanager.model.EnumLabel;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.exc.InvalidFormatException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String DATE_FORMAT_MESSAGE =
            "Invalid date format. Expected yyyy-MM-dd (e.g. 2026-12-20)";
    private static final Map<Class<?>, String> SCALAR_FORMAT_HINTS = Map.of(
            LocalDate.class, DATE_FORMAT_MESSAGE);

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
        return ResponseEntity.badRequest()
                .body(Map.of("status", 400, "message", resolveUnreadableMessage(ex)));
    }

    private static String resolveUnreadableMessage(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof InvalidFormatException ife && ife.getTargetType() != null) {
            Class<?> targetType = ife.getTargetType();
            if (targetType.isEnum()) {
                return enumErrorMessage(targetType);
            }
            String hint = SCALAR_FORMAT_HINTS.get(targetType);
            if (hint != null) {
                return hint;
            }
        }
        if (ex.getMostSpecificCause() instanceof DateTimeException) {
            return DATE_FORMAT_MESSAGE;
        }
        return "Request body is missing or not valid JSON";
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

    /** Database unavailable or connection failure during request handling. */
    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    public ResponseEntity<Map<String, Object>> handleDatabaseUnavailable(RuntimeException ex) {
        log.error("Database connection error", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("status", 503, "message", "Database is temporarily unavailable"));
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

    private static String enumErrorMessage(Class<?> enumType) {
        EnumLabel label = enumType.getAnnotation(EnumLabel.class);
        String values = Arrays.toString(enumType.getEnumConstants());
        if (label != null) {
            return "Invalid " + label.singular() + " value. Valid " + label.plural() + ": " + values;
        }
        return "Invalid value. Valid values: " + values;
    }
}