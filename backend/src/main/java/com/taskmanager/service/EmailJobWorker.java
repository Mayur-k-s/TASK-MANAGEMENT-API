package com.taskmanager.service;

import com.taskmanager.dto.request.MockEmailRequest;
import com.taskmanager.model.EmailJob;
import com.taskmanager.model.JobStatus;
import com.taskmanager.repository.EmailJobRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Polls PENDING email outbox jobs and delivers them with exponential backoff and DLQ handling. */
@Service
public class EmailJobWorker {

    private static final Logger log = LoggerFactory.getLogger(EmailJobWorker.class);
    private static final int BATCH_SIZE = 10;
    private static final int MAX_ATTEMPTS = 5;

    private final EmailJobRepository jobs;
    private final RestClient restClient;
    private final String providerUrl;
    private final Clock clock;
    private final boolean schedulingEnabled;

    public EmailJobWorker(
            EmailJobRepository jobs,
            @Value("${app.email-provider.url:http://127.0.0.1:8081/mock/email}") String providerUrl,
            @Value("${app.jobs.scheduling-enabled:true}") boolean schedulingEnabled,
            Clock clock) {
        this.jobs = jobs;
        this.restClient = RestClient.create();
        this.providerUrl = providerUrl;
        this.schedulingEnabled = schedulingEnabled;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.jobs.poll-delay-ms:1000}")
    public void scheduledPoll() {
        if (!schedulingEnabled) {
            return;
        }
        processPendingJobs();
    }

    public int processPendingJobs() {
        Instant now = Instant.now(clock);
        List<EmailJob> due = jobs.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                JobStatus.PENDING, now, PageRequest.of(0, BATCH_SIZE));

        for (EmailJob job : due) {
            deliverJob(job, now);
        }
        return due.size();
    }

    private void deliverJob(EmailJob job, Instant now) {
        try {
            restClient.post()
                    .uri(providerUrl)
                    .header("Idempotency-Key", String.valueOf(job.getId()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new MockEmailRequest(job.getRecipientEmail(), job.getSubject(), job.getBody()))
                    .retrieve()
                    .toBodilessEntity();

            job.markDone();
            jobs.save(job);
            log.info("Email job id={} taskId={} marked DONE", job.getId(), job.getTaskId());
        } catch (Exception ex) {
            job.recordFailure(ex.getMessage(), now, MAX_ATTEMPTS);
            jobs.save(job);
            if (job.getStatus() == JobStatus.DEAD) {
                log.error("Email job id={} taskId={} marked DEAD after {} attempts",
                        job.getId(), job.getTaskId(), job.getAttempts());
            } else {
                log.warn("Email job id={} failed (attempt {}/{}), nextAttemptAt={}",
                        job.getId(), job.getAttempts(), MAX_ATTEMPTS, job.getNextAttemptAt());
            }
        }
    }
}
