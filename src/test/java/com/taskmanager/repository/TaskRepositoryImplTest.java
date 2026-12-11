package com.taskmanager.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class TaskRepositoryImplTest {

    @Test
    void shouldThrowIllegalState_whenSortStrategyListMissingEnumValue() {
        EntityManager em = mock(EntityManager.class);
        TaskSpecifications specifications = new TaskSpecifications();

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new TaskRepositoryImpl(em, specifications, List.of()));

        assertEquals("Missing sort strategy for one or more TaskSort values", ex.getMessage());
    }
}
