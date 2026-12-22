package com.searchsphere.indexing;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class IndexingController {

    private static final int MAX_PROBLEMS = 20;

    private final IndexingService service;
    private final IndexQueue queue;

    public IndexingController(IndexingService service, IndexQueue queue) {
        this.service = service;
        this.queue = queue;
    }

    @GetMapping("/indexing")
    public IndexingStatus status() {
        IndexQueue.Counts counts = queue.counts();
        return new IndexingStatus(counts.waiting(), counts.failed(), counts.oldestWaitingSeconds(),
                queue.problems(MAX_PROBLEMS));
    }

    @PostMapping("/indexing/retry")
    public RetryResult retry() {
        return new RetryResult(queue.retryFailed());
    }

    @PostMapping("/reconcile")
    public IndexingService.ReconcileResult reconcile() {
        return service.reconcile();
    }

    @PostMapping("/reindex")
    public IndexingService.ReindexResult reindex() {
        return service.reindexAll();
    }

    public record IndexingStatus(long waiting, long failed, long oldestWaitingSeconds,
            List<IndexQueue.Problem> problems) {
    }

    public record RetryResult(int retried) {
    }
}
