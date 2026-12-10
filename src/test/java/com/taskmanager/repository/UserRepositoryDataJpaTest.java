package com.taskmanager.repository;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.taskmanager.model.User;
import com.taskmanager.testsupport.TestFixtures;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@Tag("slice")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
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

    @Test
    void shouldAllowDifferentCaseEmailInH2UniqueConstraint_whileMySqlDefaultCollationIsCaseInsensitive() {
        users.saveAndFlush(TestFixtures.user("Alice", "case@example.com"));

        // H2 MODE=MySQL defaults to case-sensitive VARCHAR comparison, so its unique constraint allows
        // different-case duplicates directly at the DB layer; MySQL's default collation (utf8mb4_0900_ai_ci)
        // is case-insensitive and rejects them. UserService enforces case-insensitive uniqueness in Java for both.
        assertDoesNotThrow(() -> {
            users.saveAndFlush(TestFixtures.user("Alice Upper", "CASE@EXAMPLE.COM"));
        });
        assertEquals(2L, users.count());
    }
}
