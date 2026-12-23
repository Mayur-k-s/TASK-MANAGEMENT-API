package com.taskmanager.controller;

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

import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.exception.unchecked.EmailConflictException;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.exception.unchecked.UserTaskConflictException;
import com.taskmanager.service.UserService;
import com.taskmanager.testsupport.TestFixtures;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Tag("slice")
@WebMvcTest(UserController.class)
@ActiveProfiles("test")
@DisplayName("UserController HTTP slice")
class UserControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService service;

    @Nested
    @DisplayName("create (POST)")
    class CreateTests {

        @Test
        void shouldReturn201AndUserJson_whenCreateUserValid() throws Exception {
            when(service.create(any())).thenReturn(new UserResponse(1L, "Mayur", "mayur@example.com"));

            mockMvc.perform(post("/api/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(TestFixtures.userJson("  Mayur  ", "mayur@example.com")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.name").value("Mayur"))
                    .andExpect(jsonPath("$.email").value("mayur@example.com"));

            verify(service).create(TestFixtures.createUserRequest("  Mayur  ", "mayur@example.com"));
        }

        @Test
        void shouldReturn400WithFieldErrors_whenCreateUserInvalid() throws Exception {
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
        void shouldReturn409_whenCreateDuplicateEmail() throws Exception {
            when(service.create(any())).thenThrow(new EmailConflictException("mayur@example.com"));

            mockMvc.perform(post("/api/users")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(TestFixtures.userJson("Mayur", "mayur@example.com")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.message").value("Email mayur@example.com is already used"));
        }
    }

    @Nested
    @DisplayName("read (GET)")
    class ReadTests {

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

        @Test
        void shouldReturn404_whenGetByIdMissing() throws Exception {
            when(service.getById(99L)).thenThrow(new ResourceNotFoundException("User", 99L));

            mockMvc.perform(get("/api/users/99"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message").value("User 99 not found"));
        }

        @Test
        void shouldReturn400_whenGetByIdNotNumeric() throws Exception {
            mockMvc.perform(get("/api/users/abc"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").value("Invalid value 'abc' for parameter 'id'"));

            verifyNoInteractions(service);
        }
    }

    @Nested
    @DisplayName("update and patch (PUT / PATCH)")
    class UpdateAndPatchTests {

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
    }

    @Nested
    @DisplayName("delete (DELETE)")
    class DeleteTests {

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
    }

    @Nested
    @DisplayName("HTTP protocol error handling")
    class ProtocolErrorTests {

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
}
