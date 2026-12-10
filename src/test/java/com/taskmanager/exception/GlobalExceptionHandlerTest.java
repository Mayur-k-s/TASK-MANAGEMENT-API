package com.taskmanager.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.taskmanager.exception.checked.TaskExportException;
import com.taskmanager.exception.unchecked.ApiException;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.EmailConflictException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.exception.unchecked.UserTaskConflictException;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.exc.InvalidFormatException;

@Tag("unit")
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
    }

    @ParameterizedTest(name = "{0} -> status={1}")
    @MethodSource("apiExceptions")
    void shouldReturnMappedStatusAndMessage_whenApiExceptionHandled(
            ApiException exception, HttpStatus expectedStatus, String expectedMessage) {
        ResponseEntity<Map<String, Object>> response = handler.handleApi(exception);

        assertEquals(expectedStatus, response.getStatusCode());
        assertEquals(Map.of("status", expectedStatus.value(), "message", expectedMessage), response.getBody());
    }

    static Stream<Arguments> apiExceptions() {
        return Stream.of(
                Arguments.of(new ResourceNotFoundException("Task", 42L), HttpStatus.NOT_FOUND, "Task 42 not found"),
                Arguments.of(new EmailConflictException("a@b.com"), HttpStatus.CONFLICT, "Email a@b.com is already used"),
                Arguments.of(new UserTaskConflictException(7L), HttpStatus.CONFLICT, "User 7 still has tasks; delete them first"),
                Arguments.of(new BadRequestException("At least one field must be provided"),
                        HttpStatus.BAD_REQUEST, "At least one field must be provided")
        );
    }

    @Test
    void shouldMergeMultipleFieldErrorsPerField_whenValidationFails() throws Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "email", "email is not valid"));
        binding.addError(new FieldError("request", "email", "email must be at most 254 characters"));
        binding.addError(new FieldError("request", "title", "title is required"));
        MethodParameter param = new MethodParameter(
                SampleTarget.class.getDeclaredMethod("handle", String.class), 0);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(param, binding);

        ResponseEntity<Map<String, Object>> response = handler.handleValidation(ex);
        Map<String, Object> body = response.getBody();

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(body);
        assertEquals(400, body.get("status"));
        assertEquals("Validation failed", body.get("message"));
        assertEquals(
                Map.of(
                        "email", "email is not valid; email must be at most 254 characters",
                        "title", "title is required"),
                body.get("errors"));
    }

    @ParameterizedTest(name = "unreadable: {0}")
    @MethodSource("unreadableCauses")
    void shouldReturn400WithSpecificMessage_whenBodyUnreadable(Throwable cause, String expectedMessage) {
        HttpInputMessage emptyInput = new MockHttpInputMessage(new byte[0]);
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("unreadable", cause, emptyInput);

        ResponseEntity<Map<String, Object>> response = handler.handleUnreadable(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(Map.of("status", 400, "message", expectedMessage), response.getBody());
    }

    static Stream<Arguments> unreadableCauses() {
        String genericMessage = "Request body is missing, not valid JSON, or has a bad value. "
                + "Valid statuses: [TODO, IN_PROGRESS, DONE]. Valid priorities: [LOW, MEDIUM, HIGH]";
        return Stream.of(
                Arguments.of(Named.of("LocalDate InvalidFormat",
                        InvalidFormatException.from(null, "bad", "20-12-2026", LocalDate.class)),
                        "Invalid date format. Expected yyyy-MM-dd (e.g. 2026-12-20)"),
                Arguments.of(Named.of("TaskStatus InvalidFormat",
                        InvalidFormatException.from(null, "bad", "FINISHED", TaskStatus.class)),
                        "Invalid status value. Valid statuses: [TODO, IN_PROGRESS, DONE]"),
                Arguments.of(Named.of("TaskPriority InvalidFormat",
                        InvalidFormatException.from(null, "bad", "URGENT", TaskPriority.class)),
                        "Invalid priority value. Valid priorities: [LOW, MEDIUM, HIGH]"),
                Arguments.of(Named.of("Other InvalidFormat (Long)",
                        InvalidFormatException.from(null, "bad", "abc", Long.class)),
                        genericMessage),
                Arguments.of(Named.of("DateTimeException cause",
                        new DateTimeException("Invalid date")),
                        "Invalid date format. Expected yyyy-MM-dd (e.g. 2026-12-20)"),
                Arguments.of(Named.of("Generic JSON syntax cause",
                        new RuntimeException("syntax")),
                        genericMessage)
        );
    }

    @ParameterizedTest(name = "param={2}, requiredType={1}")
    @MethodSource("typeMismatchCases")
    void shouldReturn400_whenMethodArgumentTypeMismatches(
            Object value, Class<?> requiredType, String paramName, String expectedMessage) throws Exception {
        MethodParameter param = new MethodParameter(
                SampleTarget.class.getDeclaredMethod("handle", String.class), 0);

        ResponseEntity<Map<String, Object>> response = handler.handleTypeMismatch(
                new MethodArgumentTypeMismatchException(value, requiredType, paramName, param, null));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(Map.of("status", 400, "message", expectedMessage), response.getBody());
    }

    static Stream<Arguments> typeMismatchCases() {
        return Stream.of(
                Arguments.of("URGENT", TaskPriority.class, "priority",
                        "Invalid value 'URGENT' for parameter 'priority'. Valid values: [LOW, MEDIUM, HIGH]"),
                Arguments.of("abc", Long.class, "id", "Invalid value 'abc' for parameter 'id'"),
                Arguments.of("xyz", null, "unknown", "Invalid value 'xyz' for parameter 'unknown'")
        );
    }

    @Test
    void shouldReturn409Conflict_whenDataIntegrityViolated() {
        ResponseEntity<Map<String, Object>> response = handler.handleDataIntegrity(
                new DataIntegrityViolationException("Duplicate entry 'a@b.com' for key 'users.UK'"));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals(Map.of("status", 409, "message", "Request conflicts with existing data"), response.getBody());
    }

    @Test
    void shouldReturn500_whenTaskExportFails() {
        ResponseEntity<Map<String, Object>> response = handler.handleTaskExport(
                new TaskExportException("Could not export tasks to /tmp/out.json", new IOException("disk full")));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(Map.of("status", 500, "message", "Could not export tasks to /tmp/out.json"), response.getBody());
    }

    @ParameterizedTest(name = "ErrorResponse status={1}")
    @MethodSource("springErrorResponses")
    void shouldPreserveHttpStatusAndDetailOrFallback_whenSpringErrorResponseThrown(
            Exception exception, HttpStatus expectedStatus, String expectedMessage) {
        ResponseEntity<Map<String, Object>> response = handler.handleOther(exception);

        assertEquals(expectedStatus, response.getStatusCode());
        assertEquals(Map.of("status", expectedStatus.value(), "message", expectedMessage), response.getBody());
    }

    static Stream<Arguments> springErrorResponses() {
        return Stream.of(
                Arguments.of(new HttpRequestMethodNotSupportedException(HttpMethod.PATCH.name()),
                        HttpStatus.METHOD_NOT_ALLOWED, "Method 'PATCH' is not supported."),
                Arguments.of(new ErrorResponseException(
                        HttpStatus.NOT_ACCEPTABLE, ProblemDetail.forStatus(HttpStatus.NOT_ACCEPTABLE), null),
                        HttpStatus.NOT_ACCEPTABLE, "Request failed")
        );
    }

    @Test
    void shouldReturn500_whenUnexpectedExceptionThrown() {
        ResponseEntity<Map<String, Object>> response = handler.handleOther(new IllegalStateException("boom"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(Map.of("status", 500, "message", "Something went wrong on the server"), response.getBody());
    }

    private static final class SampleTarget {
        @SuppressWarnings("unused")
        void handle(String value) {
        }
    }
}
