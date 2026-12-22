package com.searchsphere.indexing;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

// Background work. Tests switch it off and call IndexingService directly, so they stay predictable.
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "indexing.jobs-enabled", matchIfMissing = true)
public class IndexingJobs {

    private static final Logger log = LoggerFactory.getLogger(IndexingJobs.class);
    private static final Duration CHECK_INTERVAL = Duration.ofHours(1);

    private final IndexingService service;
    private Instant nextCheck = Instant.MIN;

    public IndexingJobs(IndexingService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "PT1S")
    void indexChanges() {
        int handled;
        do {
            handled = service.processDue();
        } while (handled > 0);
    }

    // Runs soon after startup, which also fills an empty index, and then every hour.
    // If a check fails, it is tried again after a minute instead of waiting for the next hour.
    @Scheduled(initialDelayString = "PT5S", fixedDelayString = "PT1M")
    void checkIndex() {
        if (Instant.now().isBefore(nextCheck)) {
            return;
        }
        try {
            service.reconcile();
            nextCheck = Instant.now().plus(CHECK_INTERVAL);
        } catch (RuntimeException exception) {
            log.warn("Index check failed, will retry in a minute: error={}", exception.getMessage());
        }
    }
}
