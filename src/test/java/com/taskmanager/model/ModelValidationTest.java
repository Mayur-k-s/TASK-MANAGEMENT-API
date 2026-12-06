package com.taskmanager.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ModelValidationTest {

    private Validator validator;

    @BeforeEach
    void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void rejectsBlankAndNullUserNamesAndEmails() {
        Set<ConstraintViolation<User>> blank = validator.validate(
                new User(null, "  ", ""));
        Set<ConstraintViolation<User>> nullValues = validator.validate(
                new User(null, null, null));

        assertTrue(blank.stream().anyMatch(v -> v.getPropertyPath().toString().equals("name")));
        assertTrue(blank.stream().anyMatch(v -> v.getPropertyPath().toString().equals("email")));
        assertTrue(nullValues.stream().anyMatch(v -> v.getPropertyPath().toString().equals("name")));
        assertTrue(nullValues.stream().anyMatch(v -> v.getPropertyPath().toString().equals("email")));
    }

    @Test
    void rejectsInvalidEmail() {
        Set<ConstraintViolation<User>> violations = validator.validate(
                new User(null, "Mayur", "not-an-email"));

        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("email")));
    }

    @Test
    void rejectsNamesEmailsAndDescriptionsOverMaximumLengths() {
        String overLimitEmail = "a".repeat(255);
        Set<ConstraintViolation<User>> userViolations = validator.validate(
                new User(null, "A".repeat(101), overLimitEmail));
        Set<ConstraintViolation<Task>> taskViolations = validator.validate(
                new Task(null, "T".repeat(101), "D".repeat(501), TaskStatus.TODO, 1L));

        assertTrue(userViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("name")));
        assertTrue(userViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("email")));
        assertTrue(taskViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("title")));
        assertTrue(taskViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("description")));
    }

    @Test
    void rejectsBlankAndNullTaskTitlesAndNullOwnerIds() {
        Set<ConstraintViolation<Task>> blank = validator.validate(
                new Task(null, "", null, TaskStatus.TODO, null));
        Set<ConstraintViolation<Task>> nullValues = validator.validate(
                new Task(null, null, null, null, null));

        assertTrue(blank.stream().anyMatch(v -> v.getPropertyPath().toString().equals("title")));
        assertTrue(blank.stream().anyMatch(v -> v.getPropertyPath().toString().equals("userId")));
        assertTrue(nullValues.stream().anyMatch(v -> v.getPropertyPath().toString().equals("title")));
        assertTrue(nullValues.stream().anyMatch(v -> v.getPropertyPath().toString().equals("userId")));
    }

    @Test
    void invalidTaskStatusTextIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> TaskStatus.valueOf("FINISHED"));
    }

    @Test
    void maximumLengthFieldsAndNullOptionalDescriptionAreAllowed() {
        String maximumLengthEmail = "a".repeat(64) + "@" + "b".repeat(63) + "."
                + "c".repeat(63) + "." + "d".repeat(61);
        User user = new User(null, "A".repeat(100), maximumLengthEmail);
        Task task = new Task(null, "T".repeat(100), null, TaskStatus.DONE, 1L);

        assertTrue(validator.validate(user).isEmpty());
        assertTrue(validator.validate(task).isEmpty());
    }
}
