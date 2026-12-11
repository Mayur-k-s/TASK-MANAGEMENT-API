package com.taskmanager.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.taskmanager.model.Task;
import com.taskmanager.model.TaskPriority;
import com.taskmanager.model.TaskSort;
import com.taskmanager.model.TaskStatus;
import com.taskmanager.model.User;
import com.taskmanager.testsupport.TestFixtures;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@Tag("slice")
@DataJpaTest
@Import({TaskSpecifications.class, PriorityTaskSortStrategy.class, DueDateTaskSortStrategy.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class TaskRepositoryDataJpaTest {

        @Autowired
        private TaskRepository tasks;

        @Autowired
        private TaskSpecifications specifications;

        @Autowired
        private UserRepository users;

        @Autowired
        private TestEntityManager em;

        @Autowired
        private EntityManagerFactory emf;

        private User alice;
        private User bob;
        private User charlie;

        private Task overdueTodo;
        private Task pastDone;
        private Task todayHigh;
        private Task futureLow;
        private Task noDateMedium;

        @BeforeEach
        void setUp() {
                alice = users.save(TestFixtures.user("Alice", "alice@example.com"));
                bob = users.save(TestFixtures.user("Bob", "bob@example.com"));
                charlie = users.save(TestFixtures.user("Charlie", "charlie@example.com"));

                overdueTodo = tasks.save(TestFixtures.task(
                                "Overdue", null, TaskStatus.TODO, alice, TestFixtures.YESTERDAY, TaskPriority.LOW));
                pastDone = tasks.save(TestFixtures.task(
                                "Finished", null, TaskStatus.DONE, alice, TestFixtures.PAST, TaskPriority.HIGH));
                todayHigh = tasks.save(TestFixtures.task(
                                "Today High", null, TaskStatus.IN_PROGRESS, bob, TestFixtures.TODAY,
                                TaskPriority.HIGH));
                futureLow = tasks.save(TestFixtures.task(
                                "Future Low", null, TaskStatus.TODO, bob, TestFixtures.FUTURE, TaskPriority.LOW));
                noDateMedium = tasks.save(TestFixtures.task(
                                "No Date", null, TaskStatus.TODO, alice, null, TaskPriority.MEDIUM));

                em.flush();
                em.clear();
        }

        @Test
        void shouldDetectExistingUserTasks_whenExistsByUserIdCalled() {
                assertTrue(tasks.existsByUserId(alice.getId()));
                assertTrue(tasks.existsByUserId(bob.getId()));
                assertFalse(tasks.existsByUserId(charlie.getId()));
        }

        @Test
        void shouldFailWithDataIntegrityViolation_whenSavingTaskWithoutOwner() {
                Task orphan = TestFixtures.task(
                                "Orphan", null, TaskStatus.TODO, null, TestFixtures.TOMORROW, TaskPriority.MEDIUM);

                assertThrows(DataIntegrityViolationException.class, () -> tasks.saveAndFlush(orphan));
        }

        @Test
        void shouldReturnAllTasksInIdOrder_whenAllFiltersNull() {
                List<Task> result = tasks.findByFilters(
                                null, null, null, null, TestFixtures.TODAY, null);

                assertEquals(
                                List.of(overdueTodo.getId(), pastDone.getId(), todayHigh.getId(),
                                                futureLow.getId(), noDateMedium.getId()),
                                result.stream().map(Task::getId).toList());
        }

        @Test
        void shouldFilterByStatusUserIdPriorityAndOverdueCombinations() {
                List<Task> onlyOverdue = tasks.findByFilters(
                                null, null, null, true, TestFixtures.TODAY, null);
                List<Task> notOverdue = tasks.findByFilters(
                                null, null, null, false, TestFixtures.TODAY, null);
                List<Task> aliceTodoLow = tasks.findByFilters(
                                TaskStatus.TODO, alice.getId(), TaskPriority.LOW, true, TestFixtures.TODAY, null);
                List<Task> unknownUser = tasks.findByFilters(
                                null, 999999L, null, null, TestFixtures.TODAY, null);
                long countTodos = tasks.count(specifications.withFilters(
                                TaskStatus.TODO, null, null, null, TestFixtures.TODAY));

                assertEquals(List.of(overdueTodo.getId()), onlyOverdue.stream().map(Task::getId).toList());
                assertEquals(4, notOverdue.size());
                assertFalse(notOverdue.stream().map(Task::getId).toList().contains(overdueTodo.getId()));
                assertEquals(List.of(overdueTodo.getId()), aliceTodoLow.stream().map(Task::getId).toList());
                assertTrue(unknownUser.isEmpty());
                assertEquals(3L, countTodos);
        }

        @Test
        void shouldSortByPriorityHighToLowAndDueDateSoonestWithNullsLast() {
                List<Task> byPriority = tasks.findByFilters(
                                null, null, null, null, TestFixtures.TODAY, TaskSort.PRIORITY);
                List<Task> byDueDate = tasks.findByFilters(
                                null, null, null, null, TestFixtures.TODAY, TaskSort.DUE_DATE);

                assertEquals(
                                List.of(TaskPriority.HIGH, TaskPriority.HIGH, TaskPriority.MEDIUM,
                                                TaskPriority.LOW, TaskPriority.LOW),
                                byPriority.stream().map(Task::getPriority).toList());

                assertEquals(
                                List.of(pastDone.getId(), overdueTodo.getId(), todayHigh.getId(),
                                                futureLow.getId(), noDateMedium.getId()),
                                byDueDate.stream().map(Task::getId).toList());
        }

        @Test
        void shouldFetchTaskOwnersInSingleSqlQueryWithoutNPlusOne_whenListingTasks() {
                Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
                boolean previous = stats.isStatisticsEnabled();
                stats.setStatisticsEnabled(true);
                stats.clear();
                try {
                        List<Task> fetched = tasks.findByFilters(
                                        null, null, null, null, TestFixtures.TODAY, null);
                        List<String> ownerEmails = fetched.stream().map(t -> t.getUser().getEmail()).toList();

                        assertEquals(5, ownerEmails.size());
                        assertEquals(1L, stats.getPrepareStatementCount());
                } finally {
                        stats.setStatisticsEnabled(previous);
                }
        }

        @Test
        void shouldMatchJavaIsOverdueAcrossAllDateAndStatusCombinations_whenFilteringOverdue() {
                List<LocalDate> dates = Arrays.asList(
                                null, TestFixtures.YESTERDAY, TestFixtures.TODAY, TestFixtures.TOMORROW);
                List<Task> matrix = new ArrayList<>();
                for (LocalDate dueDate : dates) {
                        for (TaskStatus status : TaskStatus.values()) {
                                matrix.add(tasks.save(TestFixtures.task(
                                                status + "-" + dueDate, null, status, charlie,
                                                dueDate, TaskPriority.MEDIUM)));
                        }
                }
                em.flush();
                em.clear();

                List<Task> sqlOverdue = tasks.findByFilters(
                                null, charlie.getId(), null, true, TestFixtures.TODAY, null);
                List<Task> sqlNotOverdue = tasks.findByFilters(
                                null, charlie.getId(), null, false, TestFixtures.TODAY, null);

                List<Long> expectedOverdueIds = matrix.stream()
                                .filter(t -> t.isOverdue(TestFixtures.TODAY))
                                .map(Task::getId)
                                .toList();
                List<Long> expectedNotOverdueIds = matrix.stream()
                                .filter(t -> !t.isOverdue(TestFixtures.TODAY))
                                .map(Task::getId)
                                .toList();

                assertEquals(2, expectedOverdueIds.size());
                assertEquals(10, expectedNotOverdueIds.size());
                assertEquals(expectedOverdueIds, sqlOverdue.stream().map(Task::getId).toList());
                assertEquals(expectedNotOverdueIds, sqlNotOverdue.stream().map(Task::getId).toList());
                for (Task task : matrix) {
                        boolean inSqlOverdue = sqlOverdue.stream().anyMatch(r -> r.getId().equals(task.getId()));
                        boolean inSqlNotOverdue = sqlNotOverdue.stream().anyMatch(r -> r.getId().equals(task.getId()));
                        assertEquals(task.isOverdue(TestFixtures.TODAY), inSqlOverdue);
                        assertEquals(!task.isOverdue(TestFixtures.TODAY), inSqlNotOverdue);
                }
        }
}
