package com.interview.backend.config;

import com.interview.backend.repository.CodingProblemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Generated problems are only useful while their session is alive, and the free
 * database is small, so old ones are swept out once a day.
 */
@Component
public class CodingProblemCleanup {

    private static final Logger log = LoggerFactory.getLogger(CodingProblemCleanup.class);

    private final CodingProblemRepository repository;

    @Value("${app.coding.retention-days:30}")
    private int retentionDays;

    public CodingProblemCleanup(CodingProblemRepository repository) {
        this.repository = repository;
    }

    @Scheduled(initialDelay = 10 * 60 * 1000L, fixedDelay = 24 * 60 * 60 * 1000L)
    @Transactional
    public void removeExpiredProblems() {
        try {
            repository.deleteByCreatedAtBefore(LocalDateTime.now().minusDays(retentionDays));
        } catch (Exception e) {
            log.warn("Could not clean up old coding problems: {}", e.getMessage());
        }
    }
}
