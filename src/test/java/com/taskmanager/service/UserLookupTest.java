package com.taskmanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.model.User;
import com.taskmanager.repository.UserRepository;
import com.taskmanager.testsupport.TestFixtures;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
class UserLookupTest {

    @Mock
    private UserRepository users;

    @InjectMocks
    private UserLookup userLookup;

    @Test
    void shouldReturnUser_whenFoundById() {
        User alice = TestFixtures.userWithId(1L, "Alice", "alice@example.com");
        when(users.findById(1L)).thenReturn(Optional.of(alice));

        assertEquals(alice, userLookup.findOrThrow(1L));
    }

    @Test
    void shouldThrowResourceNotFound_whenUserMissing() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> userLookup.findOrThrow(99L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("User 99 not found", ex.getMessage());
    }
}
