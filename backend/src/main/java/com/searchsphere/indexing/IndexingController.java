package com.searchsphere.indexing;

import java.util.List;

import com.searchsphere.events.Outbox;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class IndexingController {

    private static final int MAX_DEAD_LETTERS = 20;

    private final IndexingService service;
    private final Outbox outbox;
    private final DeadLetters deadLetters;
    private final IndexingConsumer consumer;
    private final ConsumerLag lag;

    public IndexingController(IndexingService service, Outbox outbox, DeadLetters deadLetters,
            IndexingConsumer consumer, ConsumerLag lag) {
        this.service = service;
        this.outbox = outbox;
        this.deadLetters = deadLetters;
        this.consumer = consumer;
        this.lag = lag;
    }

    @GetMapping("/indexing")
    public IndexingStatus status() {
        Outbox.Backlog backlog = outbox.backlog();
        return new IndexingStatus(backlog.waiting(), backlog.oldestSeconds(), lag.messages(),
                consumer.lastError(), deadLetters.count(), deadLetters.latest(MAX_DEAD_LETTERS));
    }

    @PostMapping("/dead-letters/retry")
    public RetryResult retryDeadLetters() {
        return new RetryResult(deadLetters.retryAll());
    }

    @DeleteMapping("/dead-letters/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discardDeadLetter(@PathVariable long id) {
        deadLetters.discard(id);
    }

    @PostMapping("/reconcile")
    public IndexingService.ReconcileResult reconcile() {
        return service.reconcile();
    }

    @PostMapping("/reindex")
    public IndexingService.ReindexResult reindex() {
        return service.reindexAll();
    }

    // consumerLag is null when Kafka cannot be reached.
    public record IndexingStatus(long unpublished, long oldestUnpublishedSeconds, Long consumerLag,
            String consumerError, long deadLetterCount, List<DeadLetters.DeadLetter> deadLetters) {
    }

    public record RetryResult(int retried) {
    }
}
