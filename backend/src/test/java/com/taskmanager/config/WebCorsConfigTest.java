package com.taskmanager.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.config.annotation.CorsRegistration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

@Tag("unit")
class WebCorsConfigTest {

    @Test
    void shouldRegisterNormalizedAllowedOrigins_whenConfigured() {
        WebCorsConfig config = new WebCorsConfig(new String[]{" https://app.example.com ", "", "http://localhost:3000"});
        CorsRegistry registry = mock(CorsRegistry.class);
        CorsRegistration registration = mock(CorsRegistration.class);
        when(registry.addMapping("/api/**")).thenReturn(registration);
        when(registration.allowedOriginPatterns("https://app.example.com", "http://localhost:3000"))
                .thenReturn(registration);
        when(registration.allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"))
                .thenReturn(registration);
        when(registration.allowedHeaders("Content-Type", "Authorization", "Accept", "Idempotency-Key"))
                .thenReturn(registration);

        config.addCorsMappings(registry);

        verify(registration).maxAge(3600);
    }

    @Test
    void shouldSkipCorsRegistration_whenAllowedOriginsBlankOrEmpty() {
        WebCorsConfig config = new WebCorsConfig(new String[]{"   ", ""});
        CorsRegistry registry = mock(CorsRegistry.class);

        config.addCorsMappings(registry);

        verifyNoInteractions(registry);
    }
}
