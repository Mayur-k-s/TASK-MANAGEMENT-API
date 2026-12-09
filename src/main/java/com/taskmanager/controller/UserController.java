package com.taskmanager.controller;

import com.taskmanager.dto.request.CreateUserRequest;
import com.taskmanager.dto.request.PatchUserRequest;
import com.taskmanager.dto.request.UpdateUserRequest;
import com.taskmanager.dto.response.CreateUserResponse;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Handles all the /api/users requests.
 * The controller only deals with HTTP. The real work happens in UserService.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService service;

    // Spring gives us the UserService automatically (constructor injection)
    public UserController(UserService service) {
        this.service = service;
    }

    // GET /api/users -> list every user
    @GetMapping
    public List<UserResponse> getAll() {
        return service.getAll();
    }

    // GET /api/users/5 -> the 5 in the URL becomes the id
    @GetMapping("/{id}")
    public UserResponse getById(@PathVariable Long id) {
        return service.getById(id);
    }

    // POST /api/users -> create a user from the JSON body
    // @Valid checks the rules in CreateUserRequest first; if they fail we never get in here
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED) // reply with 201 instead of 200
    public CreateUserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return service.create(request);
    }

    // PUT /api/users/5 -> id comes from the URL, new details come from the body
    @PutMapping("/{id}")
    public UserResponse update(@PathVariable Long id,
                               @Valid @RequestBody UpdateUserRequest request) {
        return service.update(id, request);
    }

    // PATCH /api/users/5 -> update only the fields sent in the JSON body
    @PatchMapping("/{id}")
    public UserResponse patch(@PathVariable Long id,
                              @Valid @RequestBody PatchUserRequest request) {
        return service.patch(id, request);
    }

    // DELETE /api/users/5 -> remove the user, nothing to send back
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT) // 204
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}