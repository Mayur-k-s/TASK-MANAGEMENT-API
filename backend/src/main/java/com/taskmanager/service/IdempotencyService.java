package com.taskmanager.service;

import com.taskmanager.dto.request.CreateTaskRequest;
import com.taskmanager.dto.response.TaskResponse;
import com.taskmanager.exception.unchecked.DuplicateTaskException;
import com.taskmanager.exception.unchecked.UnprocessableEntityException;
import com.taskmanager.model.IdempotencyKeyEntity;
import com.taskmanager.repository.IdempotencyKeyRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Enforces idempotent POST /api/tasks execution with 24h key TTL and concurrency safety. */
@Service
public class IdempotencyService {

    private static final long TTL_HOURS = 24L;

    private final IdempotencyKeyRepository keys;
    private final JsonMapper jsonMapper;
    private final Clock clock;
    private final TransactionTemplate txTemplate;

    public IdempotencyService(
            IdempotencyKeyRepository keys,
            JsonMapper jsonMapper,
            Clock clock,
            PlatformTransactionManager txManager) {
        this.keys = keys;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
        this.txTemplate = new TransactionTemplate(txManager);
    }

    public TaskResponse execute(String idempotencyKey, CreateTaskRequest request, Supplier<TaskResponse> creator) {
        String requestHash = hashRequest(request);
        Instant now = Instant.now(clock);

        Optional<IdempotencyKeyEntity> existing = keys.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            IdempotencyKeyEntity entity = existing.get();
            if (!entity.isExpired(now)) {
                return verifyHashAndDeserialize(entity, requestHash);
            }
            txTemplate.executeWithoutResult(status -> {
                keys.delete(entity);
                keys.flush();
            });
        }

        try {
            return txTemplate.execute(status -> {
                TaskResponse response = creator.get();
                String responseJson = jsonMapper.writeValueAsString(response);
                IdempotencyKeyEntity saved = new IdempotencyKeyEntity(
                        idempotencyKey,
                        requestHash,
                        responseJson,
                        now,
                        now.plus(TTL_HOURS, ChronoUnit.HOURS));
                keys.saveAndFlush(saved);
                return response;
            });
        } catch (DataIntegrityViolationException raceLost) {
            IdempotencyKeyEntity winner = keys.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> raceLost);
            return verifyHashAndDeserialize(winner, requestHash);
        } catch (DuplicateTaskException duplicate) {
            Optional<IdempotencyKeyEntity> winner = keys.findByIdempotencyKey(idempotencyKey);
            if (winner.isPresent()) {
                return verifyHashAndDeserialize(winner.get(), requestHash);
            }
            throw duplicate;
        }
    }

    private TaskResponse verifyHashAndDeserialize(IdempotencyKeyEntity entity, String requestHash) {
        if (!entity.getRequestHash().equals(requestHash)) {
            throw new UnprocessableEntityException(
                    "Idempotency-Key was already used with a different request body");
        }
        return jsonMapper.readValue(entity.getResponseJson(), TaskResponse.class);
    }

    private String hashRequest(CreateTaskRequest request) {
        try {
            String canonical = jsonMapper.writeValueAsString(request);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
