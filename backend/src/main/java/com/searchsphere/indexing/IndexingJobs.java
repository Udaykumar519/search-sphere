package com.searchsphere.indexing;

import java.time.Duration;
import java.time.Instant;

import com.searchsphere.events.Outbox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

// Background work. Tests switch it off and call each step directly, so they stay predictable.
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "indexing.jobs-enabled", matchIfMissing = true)
public class IndexingJobs {

    private static final Logger log = LoggerFactory.getLogger(IndexingJobs.class);
    private static final Duration CHECK_INTERVAL = Duration.ofHours(1);

    private final Outbox outbox;
    private final IndexingService service;
    private final KafkaAdmin kafkaAdmin;
    private final KafkaListenerEndpointRegistry consumers;
    private Instant nextCheck = Instant.MIN;

    public IndexingJobs(Outbox outbox, IndexingService service, KafkaAdmin kafkaAdmin,
            KafkaListenerEndpointRegistry consumers) {
        this.outbox = outbox;
        this.service = service;
        this.kafkaAdmin = kafkaAdmin;
        this.consumers = consumers;
    }

    @Scheduled(fixedDelayString = "PT0.5S")
    void publishEvents() {
        int published;
        do {
            published = outbox.publishPending();
        } while (published > 0);
    }

    // Consumers are started here rather than at startup, so the website also starts without Kafka.
    @Scheduled(fixedDelayString = "PT5S")
    void startConsumers() {
        if (consumers.getListenerContainers().stream().allMatch(MessageListenerContainer::isRunning)) {
            return;
        }
        try {
            if (kafkaAdmin.initialize()) { // creates missing topics; false if Kafka is unreachable
                consumers.getListenerContainers().forEach(MessageListenerContainer::start);
                log.info("Kafka consumers started");
            }
        } catch (RuntimeException exception) {
            log.warn("Kafka consumers not started, will retry: error={}", exception.getMessage());
        }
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
