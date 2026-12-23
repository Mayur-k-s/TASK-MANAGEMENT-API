package com.taskmanager.config;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskRepository;
import com.taskmanager.repository.UserRepository;
import java.time.LocalDate;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Seeds demo users A (Alice) and B (Bob) with at least one task each on non-test profiles. */
@Component
@Profile("!test")
public class DemoUserSeeder implements CommandLineRunner {

    private final UserRepository users;
    private final TaskRepository tasks;
    private final PasswordEncoder passwordEncoder;

    public DemoUserSeeder(
            UserRepository users,
            TaskRepository tasks,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.tasks = tasks;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        User alice = ensureDemoUser("Alice", "alice@example.com");
        User bob = ensureDemoUser("Bob", "bob@example.com");
        ensureDemoTask(alice, "Alice Starter Task", "Seeded task owned by User A (Alice)", TaskPriority.HIGH);
        ensureDemoTask(bob, "Bob Starter Task", "Seeded task owned by User B (Bob)", TaskPriority.MEDIUM);
    }

    private User ensureDemoUser(String name, String email) {
        return users.findByEmailIgnoreCase(email).map(existing -> {
            if (existing.getPasswordHash() == null) {
                existing.setPasswordHash(passwordEncoder.encode("password123"));
                return users.save(existing);
            }
            return existing;
        }).orElseGet(() -> users.save(new User(name, email, passwordEncoder.encode("password123"))));
    }

    private void ensureDemoTask(User owner, String title, String description, TaskPriority priority) {
        boolean hasTask = !tasks.findByFilters(null, owner.getId(), null, null, LocalDate.now(), null).isEmpty();
        if (!hasTask) {
            tasks.save(new Task(title, description, TaskStatus.TODO, owner, LocalDate.now().plusDays(7), priority));
        }
    }
}
