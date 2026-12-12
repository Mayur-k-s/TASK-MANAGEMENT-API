package com.taskmanager.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

@Tag("unit")
@DisplayName("TaskSort parsing")
class TaskSortTest {

    @ParameterizedTest(name = "rawSort=\"{0}\"")
    @NullAndEmptySource
    void shouldReturnNull_whenSortParamNullOrEmpty(String rawSort) {
        assertNull(TaskSort.fromQueryParam(rawSort));
    }

    @ParameterizedTest(name = "rawSort=\"{0}\" -> {1}")
    @CsvSource({
        "priority, PRIORITY",
        "dueDate, DUE_DATE"
    })
    void shouldReturnMatchingEnum_whenSortParamValid(String rawSort, TaskSort expected) {
        assertEquals(expected, TaskSort.fromQueryParam(rawSort));
    }

    @Test
    void shouldThrowIllegalArgument_whenSortParamUnsupported() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> TaskSort.fromQueryParam("title"));

        assertEquals("sort must be priority or dueDate", ex.getMessage());
    }
}
