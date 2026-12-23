package com.taskmanager.dto.response;

import com.taskmanager.model.EmailJob;
import com.taskmanager.model.JobStatus;
import java.time.Instant;

/** Admin view of an async email outbox job. */
public record EmailJobResponse(
        Long id,
        Long taskId,
        String recipientEmail,
        String subject,
        JobStatus status,
        int attempts,
        Instant nextAttemptAt,
        Instant createdAt,
        String lastError) {

    public static EmailJobResponse from(EmailJob job) {
        return new EmailJobResponse(
                job.getId(),
                job.getTaskId(),
                job.getRecipientEmail(),
                job.getSubject(),
                job.getStatus(),
                job.getAttempts(),
                job.getNextAttemptAt(),
                job.getCreatedAt(),
                job.getLastError());
    }
}
