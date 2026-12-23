package com.taskmanager.dto.response;

/** JWT auth response containing the RS256-signed Bearer token, expiry, and basic user profile. */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Long userId,
        String name,
        String email) {
}
