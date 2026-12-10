package com.taskmanager.controller;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.taskmanager.dto.response.CreateUserResponse;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.exception.unchecked.BadRequestException;
import com.taskmanager.exception.unchecked.EmailConflictException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.exception.unchecked.UserTaskConflictException;
import com.taskmanager.service.UserService;
import com.taskmanager.testsupport.TestFixtures;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Tag("slice")
@WebMvcTest(UserController.class)
@ActiveProfiles("test")
class UserControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService service;

    @ParameterizedTest(name = "accepted user: {0}")
    @MethodSource("validUserBoundaryAndNameCases")
    void shouldReturn201AndUserJson_whenCreateUserValidBoundaryOrName(String name, String email) throws Exception {
        String trimmedName = name.trim();
        when(service.create(any())).thenReturn(new CreateUserResponse(1L, trimmedName, email));

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson(name, email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value(trimmedName))
                .andExpect(jsonPath("$.email").value(email));

        verify(service).create(TestFixtures.createUserRequest(name, email));
    }

    static Stream<Arguments> validUserBoundaryAndNameCases() {
        return Stream.of(
                Arguments.of(Named.of("name 100 chars", "a".repeat(100)), "mayur@example.com"),
                Arguments.of(Named.of("email 254 chars", "Mayur"), TestFixtures.validEmailOfLength(254)),
                Arguments.of(Named.of("alphanumeric name Mayur2", "Mayur2"), "mayur@example.com"),
                Arguments.of(Named.of("apostrophe name O'Brien", "O'Brien"), "obrien@example.com"),
                Arguments.of(Named.of("non-Latin name मयूर", "\u092e\u092f\u0942\u0930"), "nonlatin@example.com"),
                Arguments.of(Named.of("surrounding spaces", "  Mayur  "), "spaced@example.com")
        );
    }

    @ParameterizedTest(name = "rejected length boundary: {0}")
    @MethodSource("invalidUserBoundaryCases")
    void shouldReturn400WithExactMessage_whenUserLengthExceedsLimit(
            String name, String email, String errorField, String expectedMessage) throws Exception {
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson(name, email)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors." + errorField).value(expectedMessage));

        verifyNoInteractions(service);
    }

    static Stream<Arguments> invalidUserBoundaryCases() {
        return Stream.of(
                Arguments.of(Named.of("name 101 chars", "a".repeat(101)), "mayur@example.com",
                        "name", "name must be at most 100 characters"),
                Arguments.of(Named.of("email 255 chars", "Mayur"), TestFixtures.validEmailOfLength(255),
                        "email", "email must be at most 254 characters")
        );
    }

    @ParameterizedTest(name = "rejected name without letters: \"{0}\"")
    @ValueSource(strings = {"12345", "!!!"})
    void shouldReturn400_whenUserNameContainsNoLetters(String invalidName) throws Exception {
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson(invalidName, "mayur@example.com")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.name").value("name must contain at least one letter"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn400_whenUserNameBlankSpacesOnly() throws Exception {
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson("   ", "mayur@example.com")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.name", allOf(
                        containsString("name is required"),
                        containsString("name must contain at least one letter"))));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn400_whenUserEmailInvalidFormat() throws Exception {
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson("Mayur", "not-an-email")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.email").value("email is not valid"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn400_whenCreateUserBodyIsEmptyJsonObject() throws Exception {
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.name").value("name is required"))
                .andExpect(jsonPath("$.errors.email").value("email is required"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn201_whenCreateUserIncludesUnknownExtraFields() throws Exception {
        when(service.create(any())).thenReturn(new CreateUserResponse(1L, "Mayur", "mayur@example.com"));

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJsonWithExtra("Mayur", "mayur@example.com", "role", "admin")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Mayur"))
                .andExpect(jsonPath("$.email").value("mayur@example.com"));
    }

    @Test
    void shouldReturn409_whenCreateDuplicateEmail() throws Exception {
        when(service.create(any())).thenThrow(new EmailConflictException("mayur@example.com"));

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson("Mayur", "mayur@example.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Email mayur@example.com is already used"));
    }

    @Test
    void shouldReturnUsersList_whenGetAll() throws Exception {
        when(service.getAll()).thenReturn(List.of(
                new UserResponse(1L, "Alice", "alice@example.com"),
                new UserResponse(2L, "Bob", "bob@example.com")));

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[1].email").value("bob@example.com"));
    }

    @Test
    void shouldReturnUser_whenGetByIdExists() throws Exception {
        when(service.getById(1L)).thenReturn(new UserResponse(1L, "Alice", "alice@example.com"));

        mockMvc.perform(get("/api/users/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Alice"));
    }

    @ParameterizedTest(name = "userId={0} -> 404")
    @ValueSource(longs = {0L, -1L, 99L})
    void shouldReturn404_whenGetByIdZeroNegativeOrMissing(Long id) throws Exception {
        when(service.getById(id)).thenThrow(new ResourceNotFoundException("User", id));

        mockMvc.perform(get("/api/users/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("User " + id + " not found"));
    }

    @ParameterizedTest(name = "userId={0} -> 400")
    @ValueSource(strings = {"abc", "9223372036854775808"})
    void shouldReturn400_whenGetByIdNonNumericOrExceedsLongMax(String rawId) throws Exception {
        mockMvc.perform(get("/api/users/" + rawId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid value '" + rawId + "' for parameter 'id'"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn200_whenUpdateUserValid() throws Exception {
        when(service.update(eq(1L), any())).thenReturn(new UserResponse(1L, "Alice New", "alice@example.com"));

        mockMvc.perform(put("/api/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestFixtures.userJson("Alice New", "alice@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice New"));
    }

    @Test
    void shouldReturn200_whenPatchUserValid() throws Exception {
        when(service.patch(eq(1L), any())).thenReturn(new UserResponse(1L, "Patched", "alice@example.com"));

        mockMvc.perform(patch("/api/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Patched"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Patched"));
    }

    @Test
    void shouldReturn400_whenPatchUserEmptyJsonObject() throws Exception {
        when(service.patch(eq(1L), any()))
                .thenThrow(new BadRequestException("At least one field must be provided"));

        mockMvc.perform(patch("/api/users/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("At least one field must be provided"));
    }

    @Test
    void shouldReturn204_whenDeleteUserWithoutTasks() throws Exception {
        doNothing().when(service).delete(1L);

        mockMvc.perform(delete("/api/users/1"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void shouldReturn409_whenDeleteUserWithTasks() throws Exception {
        doThrow(new UserTaskConflictException(1L)).when(service).delete(1L);

        mockMvc.perform(delete("/api/users/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("User 1 still has tasks; delete them first"));
    }

    @Test
    void shouldReturn400_whenCreateUserRequestBodyEmpty() throws Exception {
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message", containsString("Request body is missing")));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn400_whenCreateUserBodyMalformedJson() throws Exception {
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message", containsString("not valid JSON")));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn405_whenUnsupportedMethodCalledOnUsersCollection() throws Exception {
        mockMvc.perform(patch("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturn415_whenCreateUserContentTypeUnsupported() throws Exception {
        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.message", containsString("not supported")));

        verifyNoInteractions(service);
    }
}
