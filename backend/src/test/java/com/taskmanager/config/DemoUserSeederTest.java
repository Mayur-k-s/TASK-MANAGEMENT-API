package com.taskmanager.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.repository.UserRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

@Tag("unit")
class DemoUserSeederTest {

    @Test
    void shouldSeedUsersAndStarterTasks_whenEmpty() {
        UserRepository users = mock(UserRepository.class);
        TaskRepository tasks = mock(TaskRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode("password123")).thenReturn("hashed");
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tasks.findByFilters(any(), any(), any(), any(), any(LocalDate.class), any()))
                .thenReturn(List.of());

        new DemoUserSeeder(users, tasks, encoder).run();

        verify(users, times(2)).save(any(User.class));
        verify(tasks, times(2)).save(any(Task.class));
    }

    @Test
    void shouldUpdateMissingPasswordHashAndSkipExistingTasks() {
        UserRepository users = mock(UserRepository.class);
        TaskRepository tasks = mock(TaskRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode("password123")).thenReturn("hashed");

        User alice = new User("Alice", "alice@example.com");
        User bob = new User("Bob", "bob@example.com", "already-hashed");
        Task existingTask = new Task("T", null, TaskStatus.TODO, alice, null, TaskPriority.LOW);

        when(users.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(alice));
        when(users.findByEmailIgnoreCase("bob@example.com")).thenReturn(Optional.of(bob));
        when(users.save(alice)).thenReturn(alice);
        when(tasks.findByFilters(any(), any(), any(), any(), any(LocalDate.class), any()))
                .thenReturn(List.of(existingTask));

        new DemoUserSeeder(users, tasks, encoder).run();

        verify(users, times(1)).save(alice);
        verify(users, never()).save(bob);
        verify(tasks, never()).save(any(Task.class));
    }
}
