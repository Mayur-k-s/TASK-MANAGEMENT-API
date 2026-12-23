package com.taskmanager.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.taskmanager.model.User;
import com.taskmanager.testsupport.TestFixtures;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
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
@DisplayName("UserRepository JPA queries and email constraint")
class UserRepositoryDataJpaTest {

    @Autowired
    private UserRepository users;

    @Autowired
    private TestEntityManager em;

    @Test
    void shouldAssignGeneratedIdAndFindByEmailIgnoreCase_whenSaved() {
        User saved = users.save(TestFixtures.user("Alice", "Alice@Example.com"));
        em.flush();
        em.clear();

        Optional<User> exact = users.findByEmailIgnoreCase("Alice@Example.com");
        Optional<User> upper = users.findByEmailIgnoreCase("ALICE@EXAMPLE.COM");
        Optional<User> missing = users.findByEmailIgnoreCase("nobody@example.com");

        assertNotNull(saved.getId());
        assertTrue(exact.isPresent());
        assertTrue(upper.isPresent());
        assertEquals(saved.getId(), upper.get().getId());
        assertFalse(missing.isPresent());
    }

    @Test
    void shouldFailWithDataIntegrityViolation_whenExactDuplicateEmailPersisted() {
        users.saveAndFlush(TestFixtures.user("Alice", "dup@example.com"));

        assertThrows(DataIntegrityViolationException.class, () ->
                users.saveAndFlush(TestFixtures.user("Alice Two", "dup@example.com")));
    }
}
