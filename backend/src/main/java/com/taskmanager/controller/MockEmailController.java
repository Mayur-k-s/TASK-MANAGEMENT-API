package com.taskmanager.controller;

import com.taskmanager.dto.request.MockEmailRequest;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Fake flaky email provider for testing async outbox retries and idempotent delivery. */
@RestController
@RequestMapping("/mock")
public class MockEmailController {

    private static final Logger log = LoggerFactory.getLogger(MockEmailController.class);

    private volatile double failureRate;
    private volatile long delayMs;
    private final Set<String> seenKeys = ConcurrentHashMap.newKeySet();

    public MockEmailController(
            @Value("${mock.failure-rate:0.3}") double failureRate,
            @Value("${mock.delay-ms:3000}") long delayMs) {
        this.failureRate = failureRate;
        this.delayMs = delayMs;
    }

    @PostMapping("/email")
    public ResponseEntity<Map<String, Object>> sendEmail(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody MockEmailRequest request) {
        if (delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of("error", "Mock email provider interrupted"));
            }
        }

        if (failureRate > 0 && ThreadLocalRandom.current().nextDouble() < failureRate) {
            log.warn("Mock email failed intentionally (failureRate={}) Idempotency-Key={}",
                    failureRate, idempotencyKey);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Mock email provider failure"));
        }

        if (idempotencyKey != null && !idempotencyKey.isBlank() && !seenKeys.add(idempotencyKey)) {
            log.info("Mock email ignored duplicate Idempotency-Key={}", idempotencyKey);
            return ResponseEntity.ok(Map.of("status", "duplicate_ignored", "idempotencyKey", idempotencyKey));
        }

        log.info("Mock email sent to={} subject={} Idempotency-Key={}",
                request.to(), request.subject(), idempotencyKey);
        return ResponseEntity.ok(Map.of(
                "status", "sent",
                "to", request.to() != null ? request.to() : "",
                "idempotencyKey", idempotencyKey != null ? idempotencyKey : ""));
    }

    public void setFailureRate(double failureRate) {
        this.failureRate = failureRate;
    }

    public void setDelayMs(long delayMs) {
        this.delayMs = delayMs;
    }

    public Set<String> getSeenKeys() {
        return Set.copyOf(seenKeys);
    }

    public void clearSeenKeys() {
        seenKeys.clear();
    }
}
