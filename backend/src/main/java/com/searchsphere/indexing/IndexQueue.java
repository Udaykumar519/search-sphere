package com.searchsphere.indexing;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.searchsphere.product.ProductChanged;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// The list of products waiting to be indexed, stored in the index_tasks table.
@Component
public class IndexQueue {

    static final int MAX_ATTEMPTS = 10;

    private final JdbcClient jdbc;
    private final JdbcTemplate batch;

    public IndexQueue(JdbcClient jdbc, JdbcTemplate batch) {
        this.jdbc = jdbc;
        this.batch = batch;
    }

    // Runs in the same transaction as the product change (MANDATORY fails if there is none), so
    // either both are saved or neither is. Keeps the first requested_at, to show the true delay.
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onProductChanged(ProductChanged change) {
        jdbc.sql("""
                INSERT INTO index_tasks (product_id, version) VALUES (:id, :version)
                ON CONFLICT (product_id) DO UPDATE SET version = excluded.version, attempts = 0,
                    next_attempt_at = now(), failed = false, last_error = NULL
                """).param("id", change.productId()).param("version", change.version()).update();
    }

    // Queues products by id and version, leaving any that are already waiting or failed untouched.
    public void addMissing(Map<Long, Long> versionsById) {
        batch.batchUpdate("INSERT INTO index_tasks (product_id, version) VALUES (?, ?) ON CONFLICT DO NOTHING",
                versionsById.entrySet().stream()
                        .map(entry -> new Object[] {entry.getKey(), entry.getValue()}).toList());
    }

    public List<Task> due(int limit) {
        return jdbc.sql("""
                SELECT product_id, version, attempts FROM index_tasks
                WHERE NOT failed AND next_attempt_at <= now() ORDER BY requested_at, product_id LIMIT :limit
                """).param("limit", limit).query(Task.class).list();
    }

    // Matching on the version keeps the task if the product changed again in the meantime.
    public void complete(List<Task> tasks) {
        batch.batchUpdate("DELETE FROM index_tasks WHERE product_id = ? AND version = ?",
                tasks.stream().map(task -> new Object[] {task.productId(), task.version()}).toList());
    }

    // For an outage: not the product's fault, so it does not count towards MAX_ATTEMPTS.
    public void postpone(List<Task> tasks, String error, Duration delay) {
        batch.batchUpdate("""
                UPDATE index_tasks SET next_attempt_at = now() + make_interval(secs => ?), last_error = ?
                WHERE product_id = ? AND version = ?
                """, tasks.stream()
                .map(task -> new Object[] {delay.toSeconds(), error, task.productId(), task.version()}).toList());
    }

    // For rejected data: waits twice as long after each attempt, then gives up until someone retries it.
    public void reject(Task task, String error) {
        int attempts = task.attempts() + 1;
        jdbc.sql("""
                UPDATE index_tasks SET attempts = :attempts, failed = :failed, last_error = :error,
                    next_attempt_at = now() + make_interval(secs => :delay)
                WHERE product_id = :id AND version = :version
                """).param("attempts", attempts).param("failed", attempts >= MAX_ATTEMPTS).param("error", error)
                .param("delay", Math.min(1 << attempts, 300))
                .param("id", task.productId()).param("version", task.version()).update();
    }

    public int retryFailed() {
        return jdbc.sql("UPDATE index_tasks SET failed = false, attempts = 0, next_attempt_at = now() WHERE failed")
                .update();
    }

    public Counts counts() {
        return jdbc.sql("""
                SELECT count(*) FILTER (WHERE NOT failed) AS waiting, count(*) FILTER (WHERE failed) AS failed,
                    coalesce(extract(epoch FROM now() - min(requested_at) FILTER (WHERE NOT failed)), 0)::bigint
                        AS oldest_waiting_seconds
                FROM index_tasks
                """).query(Counts.class).single();
    }

    public List<Problem> problems(int limit) {
        return jdbc.sql("""
                SELECT product_id, attempts, failed, last_error, requested_at FROM index_tasks
                WHERE last_error IS NOT NULL ORDER BY failed DESC, requested_at, product_id LIMIT :limit
                """).param("limit", limit).query((row, number) -> new Problem(row.getLong("product_id"),
                        row.getInt("attempts"), row.getBoolean("failed"), row.getString("last_error"),
                        row.getTimestamp("requested_at").toInstant())).list();
    }

    public record Task(long productId, long version, int attempts) {
    }

    public record Counts(long waiting, long failed, long oldestWaitingSeconds) {
    }

    public record Problem(long productId, int attempts, boolean failed, String lastError, Instant requestedAt) {
    }
}
