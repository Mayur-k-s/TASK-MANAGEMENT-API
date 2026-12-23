package com.taskmanager.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** Outbox job row for sending task assignment emails asynchronously with retries. */
@Entity
@Table(name = "email_jobs", indexes = @Index(name = "idx_email_jobs_status_next", columnList = "status, next_attempt_at"))
public class EmailJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "recipient_email", nullable = false, length = 254)
    private String recipientEmail;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(nullable = false, length = 1000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private JobStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    protected EmailJob() {
    }

    public EmailJob(Long taskId, String recipientEmail, String subject, String body, Instant now) {
        this.taskId = taskId;
        this.recipientEmail = recipientEmail;
        this.subject = subject;
        this.body = body;
        this.status = JobStatus.PENDING;
        this.attempts = 0;
        this.nextAttemptAt = now;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public Long getTaskId() {
        return taskId;
    }

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public JobStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getLastError() {
        return lastError;
    }

    public void markDone() {
        this.status = JobStatus.DONE;
        this.lastError = null;
    }

    public void recordFailure(String error, Instant now, int maxAttempts) {
        this.attempts += 1;
        this.lastError = error != null && error.length() > 500 ? error.substring(0, 500) : error;
        if (this.attempts >= maxAttempts) {
            this.status = JobStatus.DEAD;
        } else {
            long delaySeconds = 1L << this.attempts;
            this.nextAttemptAt = now.plusSeconds(delaySeconds);
        }
    }

    public void resetForRetry(Instant now) {
        this.status = JobStatus.PENDING;
        this.attempts = 0;
        this.nextAttemptAt = now;
        this.lastError = null;
    }
}
