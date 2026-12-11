package com.taskmanager.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.testsupport.TestFixtures;
import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;

@Tag("unit")
class TaskDueDateValidatorTest {

    private final TaskDueDateValidator validator = new TaskDueDateValidator();

    @ParameterizedTest(name = "new={0}, existing={1}")
    @MethodSource("allowedDueDates")
    void shouldAllowDueDate_whenNullEqualToStoredOrNotInPast(LocalDate dueDate, LocalDate existingDueDate) {
        assertDoesNotThrow(() -> validator.validateNotPast(dueDate, existingDueDate, TestFixtures.TODAY));
    }

    static Stream<Arguments> allowedDueDates() {
        return Stream.of(
                Arguments.of(null, null),
                Arguments.of(TestFixtures.TODAY, null),
                Arguments.of(TestFixtures.TOMORROW, null),
                Arguments.of(TestFixtures.PAST, TestFixtures.PAST)
        );
    }

    @Test
    void shouldThrowBadRequest_whenDueDateIsDifferentPastDate() {
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> validator.validateNotPast(TestFixtures.YESTERDAY, TestFixtures.PAST, TestFixtures.TODAY));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("dueDate must not be in the past", ex.getMessage());
    }
}
