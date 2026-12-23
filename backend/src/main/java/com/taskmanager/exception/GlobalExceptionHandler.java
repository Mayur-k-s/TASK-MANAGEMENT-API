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

    /** Translates domain/HTTP ApiExceptions into matching JSON status responses. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> handleApiException(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(errorBody(ex.getStatus(), ex.getMessage()));
    }

    /** Formats @Valid field errors, joining multiple messages per field with "; ". */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationError(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> errors.merge(e.getField(), e.getDefaultMessage(), (a, b) -> a + "; " + b));
        return ResponseEntity.badRequest().body(Map.of(
                "status", HttpStatus.BAD_REQUEST.value(),
                "message", "Validation failed",
                "errors", errors));
    }

    /** Handles malformed JSON, missing request bodies, invalid dates, or bad enum values. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadableRequest(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(errorBody(HttpStatus.BAD_REQUEST, resolveUnreadableMessage(ex)));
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

    /** Handles invalid query or path parameter conversions (e.g. non-numeric ID or unknown enum). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String message = "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'";
        Class<?> requiredType = ex.getRequiredType();
        if (requiredType != null && requiredType.isEnum()) {
            message += ". Valid values: " + Arrays.toString(requiredType.getEnumConstants());
        }
        return ResponseEntity.badRequest().body(errorBody(HttpStatus.BAD_REQUEST, message));
    }

    /** Translates database unique or foreign-key conflicts into HTTP 409 without exposing SQL details. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation", ex);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(errorBody(HttpStatus.CONFLICT, "Request conflicts with existing data"));
    }

    /** Translates database connectivity or transaction startup failures into HTTP 503. */
    @ExceptionHandler({DataAccessResourceFailureException.class, CannotCreateTransactionException.class})
    public ResponseEntity<Map<String, Object>> handleDatabaseUnavailable(RuntimeException ex) {
        log.error("Database connection error", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(errorBody(HttpStatus.SERVICE_UNAVAILABLE, "Database is temporarily unavailable"));
    }

    /** Preserves Spring MVC HTTP error statuses (404, 405, 415) and maps unexpected failures to 500. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpectedException(Exception ex) {
        if (ex instanceof ErrorResponse errorResponse) {
            int statusCode = errorResponse.getStatusCode().value();
            String detail = Objects.requireNonNullElse(errorResponse.getBody().getDetail(), "Request failed");
            return ResponseEntity.status(statusCode).body(errorBody(statusCode, detail));
        }
        log.error("Unexpected error", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(errorBody(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on the server"));
    }

    private static Map<String, Object> errorBody(HttpStatus status, String message) {
        return errorBody(status.value(), message);
    }

    private static Map<String, Object> errorBody(int statusCode, String message) {
        return Map.of("status", statusCode, "message", message);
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