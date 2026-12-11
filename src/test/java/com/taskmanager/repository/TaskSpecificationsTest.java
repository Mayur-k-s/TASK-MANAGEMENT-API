package com.taskmanager.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class TaskSpecificationsTest {

    @Test
    void shouldThrowIllegalState_whenSortStrategyListMissingEnumValue() {
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new TaskSpecifications(List.of()));

        assertEquals("Missing sort strategy for one or more TaskSort values", ex.getMessage());
    }
}
