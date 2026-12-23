package com.taskmanager.controller;

import com.taskmanager.dto.response.EmailJobResponse;
import com.taskmanager.exception.unchecked.ResourceNotFoundException;
import com.taskmanager.model.EmailJob;
import com.taskmanager.model.JobStatus;
import com.taskmanager.repository.EmailJobRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin endpoints for inspecting dead-letter email jobs and retrying them. */
@RestController
@RequestMapping("/api/admin/jobs")
public class AdminJobController {

    private final EmailJobRepository jobs;
    private final Clock clock;

    public AdminJobController(EmailJobRepository jobs, Clock clock) {
        this.jobs = jobs;
        this.clock = clock;
    }

    @GetMapping
    public List<EmailJobResponse> list(@RequestParam(required = false) JobStatus status) {
        List<EmailJob> result = status != null
                ? jobs.findByStatusOrderByIdDesc(status)
                : jobs.findAllByOrderByIdDesc();
        return result.stream().map(EmailJobResponse::from).toList();
    }

    @PostMapping("/{id}/retry")
    public EmailJobResponse retry(@PathVariable Long id) {
        EmailJob job = jobs.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("EmailJob", id));
        job.resetForRetry(Instant.now(clock));
        return EmailJobResponse.from(jobs.save(job));
    }
}
