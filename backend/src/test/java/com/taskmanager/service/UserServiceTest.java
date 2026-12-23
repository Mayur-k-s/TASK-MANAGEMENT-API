package com.taskmanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.taskmanager.dto.request.CreateUserRequest;
import com.taskmanager.dto.request.PatchUserRequest;
import com.taskmanager.dto.request.UpdateUserRequest;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.EmailConflictException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.exception.unchecked.UserTaskConflictException;
import com.taskmanager.mapper.UserMapper;
import com.taskmanager.model.User;
import com.taskmanager.repository.TaskOwnershipQuery;
import com.taskmanager.repository.UserRepository;
import com.taskmanager.testsupport.TestFixtures;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
@DisplayName("UserService unit behavior")
class UserServiceTest {

    @Mock
    private UserRepository users;

    @Mock
    private UserLookup userLookup;

    @Mock
    private TaskOwnershipQuery taskOwnership;

    @Mock
    private UserMapper mapper;

    @InjectMocks
    private UserService service;

    private User alice;

    @BeforeEach
    void setUp() {
        alice = TestFixtures.userWithId(1L, "Alice", "alice@example.com");
    }

    private static UserResponse responseFor(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail());
    }

    @Nested
    @DisplayName("read (GET)")
    class ReadTests {

        @Test
        void shouldReturnAllUsers_whenGetAllCalled() {
            List<User> entities = List.of(alice);
            List<UserResponse> expected = List.of(responseFor(alice));
            when(users.findAll()).thenReturn(entities);
            when(mapper.toResponseList(entities)).thenReturn(expected);

            List<UserResponse> actual = service.getAll();

            assertEquals(expected, actual);
            verify(users).findAll();
        }

        @Test
        void shouldReturnUser_whenGetByIdExists() {
            UserResponse expected = responseFor(alice);
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(mapper.toResponse(alice)).thenReturn(expected);

            assertEquals(expected, service.getById(1L));
        }

        @Test
        void shouldThrowNotFound_whenGetByIdMissing() {
            when(userLookup.findOrThrow(99L)).thenThrow(new ResourceNotFoundException("User", 99L));

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> service.getById(99L));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("User 99 not found", ex.getMessage());
        }
    }

    @Nested
    @DisplayName("create (POST)")
    class CreateTests {

        @Test
        void shouldCreateUser_whenEmailUnused() {
            CreateUserRequest req = TestFixtures.createUserRequest("  Alice  ", "alice@example.com");
            User unsaved = TestFixtures.user("Alice", "alice@example.com");
            UserResponse expected = responseFor(alice);
            when(users.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.empty());
            when(mapper.toEntity(req)).thenReturn(unsaved);
            when(users.save(unsaved)).thenReturn(alice);
            when(mapper.toResponse(alice)).thenReturn(expected);

            assertEquals(expected, service.create(req));
            verify(users).save(unsaved);
        }

        @Test
        void shouldThrowEmailConflict_whenCreateEmailAlreadyUsed() {
            CreateUserRequest req = TestFixtures.createUserRequest("Bob", "ALICE@example.com");
            when(users.findByEmailIgnoreCase("ALICE@example.com")).thenReturn(Optional.of(alice));

            EmailConflictException ex = assertThrows(EmailConflictException.class, () -> service.create(req));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("Email ALICE@example.com is already used", ex.getMessage());
            verify(users, never()).save(any());
        }
    }

    @Nested
    @DisplayName("update (PUT)")
    class UpdateTests {

        @Test
        void shouldUpdateUser_whenKeepingOwnEmailCaseInsensitive() {
            UpdateUserRequest req = TestFixtures.updateUserRequest("Alice Updated", "ALICE@EXAMPLE.COM");
            User updated = TestFixtures.userWithId(1L, "Alice Updated", "ALICE@EXAMPLE.COM");
            UserResponse expected = responseFor(updated);
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(users.findByEmailIgnoreCase("ALICE@EXAMPLE.COM")).thenReturn(Optional.of(alice));
            when(mapper.applyUpdate(alice, req)).thenReturn(updated);
            when(users.save(updated)).thenReturn(updated);
            when(mapper.toResponse(updated)).thenReturn(expected);

            assertEquals(expected, service.update(1L, req));
            verify(users).save(updated);
        }

        @Test
        void shouldThrowNotFound_whenUpdateMissingUser() {
            UpdateUserRequest req = TestFixtures.updateUserRequest("Alice", "alice@example.com");
            when(userLookup.findOrThrow(99L)).thenThrow(new ResourceNotFoundException("User", 99L));

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> service.update(99L, req));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("User 99 not found", ex.getMessage());
            verify(users, never()).findByEmailIgnoreCase(any());
            verify(users, never()).save(any());
        }

        @Test
        void shouldThrowEmailConflict_whenUpdateUsesAnotherUsersEmail() {
            User bob = TestFixtures.userWithId(2L, "Bob", "bob@example.com");
            UpdateUserRequest req = TestFixtures.updateUserRequest("Alice", "BOB@example.com");
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(users.findByEmailIgnoreCase("BOB@example.com")).thenReturn(Optional.of(bob));

            EmailConflictException ex = assertThrows(EmailConflictException.class, () -> service.update(1L, req));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("Email BOB@example.com is already used", ex.getMessage());
            verify(users, never()).save(any());
        }
    }

    @Nested
    @DisplayName("patch (PATCH)")
    class PatchTests {

        @Test
        void shouldThrowBadRequest_whenPatchBodyHasNoFields() {
            PatchUserRequest empty = TestFixtures.patchUserRequest(null, null);

            BadRequestException ex = assertThrows(BadRequestException.class, () -> service.patch(1L, empty));

            assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
            assertEquals("At least one field must be provided", ex.getMessage());
            verifyNoInteractions(users, taskOwnership);
        }

        @Test
        void shouldPatchNameOnly_whenEmailNull() {
            PatchUserRequest req = TestFixtures.patchUserRequest("Alice B", null);
            User patched = TestFixtures.userWithId(1L, "Alice B", "alice@example.com");
            UserResponse expected = responseFor(patched);
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(mapper.applyPatch(alice, req)).thenReturn(patched);
            when(users.save(patched)).thenReturn(patched);
            when(mapper.toResponse(patched)).thenReturn(expected);

            assertEquals(expected, service.patch(1L, req));
            verify(users, never()).findByEmailIgnoreCase(any());
            verify(users).save(patched);
        }

        @Test
        void shouldPatchBothFields_whenNewEmailUnused() {
            PatchUserRequest req = TestFixtures.patchUserRequest("Alice B", "alice.new@example.com");
            User patched = TestFixtures.userWithId(1L, "Alice B", "alice.new@example.com");
            UserResponse expected = responseFor(patched);
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(users.findByEmailIgnoreCase("alice.new@example.com")).thenReturn(Optional.empty());
            when(mapper.applyPatch(alice, req)).thenReturn(patched);
            when(users.save(patched)).thenReturn(patched);
            when(mapper.toResponse(patched)).thenReturn(expected);

            assertEquals(expected, service.patch(1L, req));
            verify(users).findByEmailIgnoreCase("alice.new@example.com");
            verify(users).save(patched);
        }

        @Test
        void shouldThrowEmailConflict_whenPatchEmailBelongsToAnotherUser() {
            User bob = TestFixtures.userWithId(2L, "Bob", "bob@example.com");
            PatchUserRequest req = TestFixtures.patchUserRequest(null, "bob@example.com");
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(users.findByEmailIgnoreCase("bob@example.com")).thenReturn(Optional.of(bob));

            EmailConflictException ex = assertThrows(EmailConflictException.class, () -> service.patch(1L, req));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("Email bob@example.com is already used", ex.getMessage());
            verify(users, never()).save(any());
        }

        @Test
        void shouldThrowNotFound_whenPatchMissingUser() {
            PatchUserRequest req = TestFixtures.patchUserRequest("Ghost", null);
            when(userLookup.findOrThrow(99L)).thenThrow(new ResourceNotFoundException("User", 99L));

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> service.patch(99L, req));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("User 99 not found", ex.getMessage());
            verify(users, never()).save(any());
        }

        @Test
        void shouldPatchUser_whenKeepingOwnEmailCaseInsensitive() {
            PatchUserRequest req = TestFixtures.patchUserRequest(null, "ALICE@EXAMPLE.COM");
            User patched = TestFixtures.userWithId(1L, "Alice", "ALICE@EXAMPLE.COM");
            UserResponse expected = responseFor(patched);
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(users.findByEmailIgnoreCase("ALICE@EXAMPLE.COM")).thenReturn(Optional.of(alice));
            when(mapper.applyPatch(alice, req)).thenReturn(patched);
            when(users.save(patched)).thenReturn(patched);
            when(mapper.toResponse(patched)).thenReturn(expected);

            assertEquals(expected, service.patch(1L, req));
            verify(users).save(patched);
        }
    }

    @Nested
    @DisplayName("delete (DELETE)")
    class DeleteTests {

        @Test
        void shouldDeleteUser_whenUserHasNoTasks() {
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(taskOwnership.existsByUserId(1L)).thenReturn(false);

            service.delete(1L);

            verify(users).delete(alice);
        }

        @Test
        void shouldThrowNotFound_whenDeleteMissingUser() {
            when(userLookup.findOrThrow(99L)).thenThrow(new ResourceNotFoundException("User", 99L));

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> service.delete(99L));

            assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
            assertEquals("User 99 not found", ex.getMessage());
            verify(users, never()).delete(any());
        }

        @Test
        void shouldThrowUserTaskConflict_whenDeleteUserStillHasTasks() {
            when(userLookup.findOrThrow(1L)).thenReturn(alice);
            when(taskOwnership.existsByUserId(1L)).thenReturn(true);

            UserTaskConflictException ex = assertThrows(UserTaskConflictException.class, () -> service.delete(1L));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("User 1 still has tasks; delete them first", ex.getMessage());
            verify(users, never()).delete(any());
        }
    }
}
