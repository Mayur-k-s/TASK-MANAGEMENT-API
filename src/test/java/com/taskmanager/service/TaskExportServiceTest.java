package com.taskmanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.taskmanager.exception.checked.TaskExportException;
import com.taskmanager.mapper.TaskMapper;
import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.testsupport.TestFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
class TaskExportServiceTest {

    @Mock
    private TaskRepository tasks;

    private TaskMapper mapper;
    private JsonMapper jsonMapper;
    private TaskExportService exportService;

    @BeforeEach
    void setUp() {
        mapper = new TaskMapper(TestFixtures.FIXED_CLOCK);
        jsonMapper = JsonMapper.builder().build();
        exportService = new TaskExportService(tasks, mapper, jsonMapper);
    }

    @Test
    void shouldExportTasksAsJson_whenDestinationWritable(@TempDir Path tempDir) throws Exception {
        User alice = TestFixtures.userWithId(1L, "Alice", "alice@example.com");
        Task t = TestFixtures.taskWithId(
                10L, "Export me", "Details", TaskStatus.TODO, alice, TestFixtures.YESTERDAY, TaskPriority.HIGH);
        when(tasks.findAll()).thenReturn(List.of(t));
        Path out = tempDir.resolve("nested/tasks-export.json");

        exportService.exportJsonTo(out);

        assertTrue(Files.exists(out));
        var parsed = jsonMapper.readValue(Files.readString(out), new TypeReference<List<java.util.Map<String, Object>>>() {});
        assertEquals(1, parsed.size());
        assertEquals(10, ((Number) parsed.getFirst().get("id")).intValue());
        assertEquals("Export me", parsed.getFirst().get("title"));
        assertEquals("2026-12-09", parsed.getFirst().get("dueDate"));
        assertEquals("HIGH", parsed.getFirst().get("priority"));
        assertEquals(true, parsed.getFirst().get("overdue"));
    }

    @Test
    void shouldThrowTaskExportException_whenDestinationIsExistingDirectory(@TempDir Path tempDir) {
        when(tasks.findAll()).thenReturn(List.of());

        TaskExportException ex = assertThrows(TaskExportException.class,
                () -> exportService.exportJsonTo(tempDir));

        assertTrue(ex.getMessage().startsWith("Could not export tasks to "));
        assertInstanceOf(IOException.class, ex.getCause());
    }

    @Test
    void shouldThrowTaskExportException_whenDestinationHasNoParent() {
        when(tasks.findAll()).thenReturn(List.of());
        Path rootPath = Path.of("/");

        TaskExportException ex = assertThrows(TaskExportException.class,
                () -> exportService.exportJsonTo(rootPath));

        assertEquals("Could not export tasks to /", ex.getMessage());
        assertInstanceOf(IOException.class, ex.getCause());
    }
}
