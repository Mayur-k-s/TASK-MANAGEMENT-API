package com.taskmanager.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;

@Tag("unit")
class TaskSortTest {

    @ParameterizedTest(name = "rawSort=\"{0}\"")
    @NullAndEmptySource
    void shouldReturnNull_whenSortParamNullOrEmpty(String rawSort) {
        assertNull(TaskSort.fromQueryParam(rawSort));
    }

    @Test
    void shouldReturnMatchingEnum_whenSortParamValid() {
        assertEquals(TaskSort.PRIORITY, TaskSort.fromQueryParam("priority"));
        assertEquals(TaskSort.DUE_DATE, TaskSort.fromQueryParam("dueDate"));
    }

    @Test
    void shouldThrowIllegalArgument_whenSortParamUnsupported() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> TaskSort.fromQueryParam("title"));

        assertEquals("sort must be priority or dueDate", ex.getMessage());
    }
}
