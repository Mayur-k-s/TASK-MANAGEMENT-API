package com.taskmanager.service;

import com.taskmanager.config.RsaKeyProperties;
import com.taskmanager.dto.request.LoginRequest;
import com.taskmanager.dto.request.RegisterRequest;
import com.taskmanager.dto.response.LoginResponse;
import com.taskmanager.dto.response.UserResponse;
import com.taskmanager.exception.unchecked.EmailConflictException;
import com.taskmanager.exception.unchecked.UnauthorizedException;
import com.taskmanager.model.User;
import com.taskmanager.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authenticates or registers users and issues RS256-signed JWT tokens. */
@Service
public class AuthService {

    private static final long TOKEN_TTL_MINUTES = 15L;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final RsaKeyProperties rsaKeys;

    public AuthService(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            RsaKeyProperties rsaKeys) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.rsaKeys = rsaKeys;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String identifier = request.username().trim();
        User user = users.findByEmailIgnoreCase(identifier)
                .or(() -> users.findByNameIgnoreCase(identifier))
                .orElseThrow(() -> new UnauthorizedException("Invalid username or password"));

        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid username or password");
        }

        return issueResponse(user);
    }

    @Transactional
    public LoginResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim();
        users.findByEmailIgnoreCase(normalizedEmail).ifPresent(existing -> {
            throw new EmailConflictException(normalizedEmail);
        });

        User saved = users.save(new User(
                request.name().trim(),
                normalizedEmail,
                passwordEncoder.encode(request.password())));
        return issueResponse(saved);
    }

    @Transactional(readOnly = true)
    public UserResponse me(Long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("Authenticated user no longer exists"));
        return new UserResponse(user.getId(), user.getName(), user.getEmail());
    }

    private LoginResponse issueResponse(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(TOKEN_TTL_MINUTES, ChronoUnit.MINUTES);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(rsaKeys.issuer())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(String.valueOf(user.getId()))
                .build();

        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        return new LoginResponse(
                token,
                "Bearer",
                TOKEN_TTL_MINUTES * 60,
                user.getId(),
                user.getName(),
                user.getEmail());
    }
}
