package com.taskmanager.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.taskmanager.dto.request.CreateUserRequest;
import com.taskmanager.dto.request.PatchUserRequest;
import com.taskmanager.dto.request.UpdateUserRequest;
import com.taskmanager.dto.response.CreateUserResponse;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.model.User;
import com.taskmanager.testsupport.TestFixtures;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@Tag("unit")
class UserMapperTest {

    private UserMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new UserMapper();
    }

    @Test
    void shouldTrimNameAndLeaveIdNull_whenMappingCreateRequest() {
        CreateUserRequest request = TestFixtures.createUserRequest("  Mayur K  ", "mayur@example.com");

        User entity = mapper.toEntity(request);

        assertNull(entity.getId());
        assertEquals("Mayur K", entity.getName());
        assertEquals("mayur@example.com", entity.getEmail());
    }

    @Test
    void shouldReplaceFieldsAndTrimName_whenApplyingUpdate() {
        User existing = TestFixtures.userWithId(5L, "Old Name", "old@example.com");
        UpdateUserRequest request = TestFixtures.updateUserRequest("  New Name ", "new@example.com");

        User result = mapper.applyUpdate(existing, request);

        assertEquals(5L, result.getId());
        assertEquals("New Name", result.getName());
        assertEquals("new@example.com", result.getEmail());
    }

    @ParameterizedTest(name = "patch({0}) -> name={1}, email={2}")
    @MethodSource("patchCases")
    void shouldUpdateOnlyNonNullFields_whenApplyingPatch(
            PatchUserRequest request, String expectedName, String expectedEmail) {
        User existing = TestFixtures.userWithId(5L, "Mayur", "mayur@example.com");

        mapper.applyPatch(existing, request);

        assertEquals(expectedName, existing.getName());
        assertEquals(expectedEmail, existing.getEmail());
    }

    static Stream<Arguments> patchCases() {
        return Stream.of(
                Arguments.of(Named.of("name only trimmed",
                                TestFixtures.patchUserRequest("  Trimmed Name  ", null)),
                        "Trimmed Name",
                        "mayur@example.com"),
                Arguments.of(Named.of("email only",
                                TestFixtures.patchUserRequest(null, "new@example.com")),
                        "Mayur",
                        "new@example.com")
        );
    }

    @Test
    void shouldConvertEntitiesToResponseDtos() {
        User u1 = TestFixtures.userWithId(1L, "Alice", "alice@example.com");
        User u2 = TestFixtures.userWithId(2L, "Bob", "bob@example.com");

        CreateUserResponse created = mapper.toCreateResponse(u1);
        UserResponse single = mapper.toResponse(u1);
        List<UserResponse> list = mapper.toResponseList(List.of(u1, u2));

        assertEquals(new CreateUserResponse(1L, "Alice", "alice@example.com"), created);
        assertEquals(new UserResponse(1L, "Alice", "alice@example.com"), single);
        assertEquals(List.of(
                new UserResponse(1L, "Alice", "alice@example.com"),
                new UserResponse(2L, "Bob", "bob@example.com")), list);
    }
}
