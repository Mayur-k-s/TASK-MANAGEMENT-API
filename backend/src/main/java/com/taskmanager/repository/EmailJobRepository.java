package com.taskmanager.repository;

import com.taskmanager.model.EmailJob;
import com.taskmanager.model.JobStatus;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailJobRepository extends JpaRepository<EmailJob, Long> {

    List<EmailJob> findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            JobStatus status, Instant now, Pageable pageable);

    List<EmailJob> findByStatusOrderByIdDesc(JobStatus status);

    List<EmailJob> findAllByOrderByIdDesc();
}
