package com.searchsphere.events;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.searchsphere.product.ProductChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

// Events are saved with the product change and published to Kafka afterwards.
@Component
public class Outbox {

    private static final Logger log = LoggerFactory.getLogger(Outbox.class);
    private static final int BATCH_SIZE = 500;
    private static final Duration OUTAGE_DELAY = Duration.ofSeconds(5);
    private static final long PUBLISHER_LOCK = 7_301; // any fixed number, used only here

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private volatile Instant retryAt = Instant.MIN;

    public Outbox(JdbcClient jdbc, KafkaTemplate<String, String> kafka, JsonMapper json) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.json = json;
    }

    // Runs in the same transaction as the product change (MANDATORY fails if there is none), so
    // either both are saved or neither is.
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onProductChanged(ProductChanged change) {
        String type = switch (change.type()) {
            case CREATED -> "ProductCreated";
            case UPDATED -> "ProductUpdated";
            case DELETED -> "ProductDeleted";
        };
        add(type, change.productId(), change.version());
    }

    @Transactional
    public void add(String type, long productId, long version) {
        jdbc.sql("INSERT INTO outbox_events (type, product_id, version) VALUES (:type, :id, :version)")
                .param("type", type).param("id", productId).param("version", version).update();
    }

    // Publishes the oldest waiting events and returns how many Kafka confirmed. An event is removed only
    // after that confirmation, so a crash in between publishes it twice rather than losing it.
    @Transactional
    public int publishPending() {
        if (Instant.now().isBefore(retryAt)) {
            return 0;
        }
        // With several app servers, only one publishes at a time, which keeps events in order.
        if (!jdbc.sql("SELECT pg_try_advisory_xact_lock(:lock)").param("lock", PUBLISHER_LOCK)
                .query(Boolean.class).single()) {
            return 0;
        }
        List<Row> rows = jdbc.sql("""
                SELECT id, type, product_id, version, occurred_at FROM outbox_events ORDER BY id LIMIT :limit
                """).param("limit", BATCH_SIZE).query((row, number) -> new Row(row.getLong("id"),
                        row.getString("type"), row.getLong("product_id"), row.getLong("version"),
                        row.getTimestamp("occurred_at").toInstant())).list();

        String error = null;
        Map<Long, CompletableFuture<?>> sends = new LinkedHashMap<>();
        for (Row row : rows) {
            ProductEvent event = new ProductEvent(ProductEvent.SCHEMA_VERSION, row.id(), row.type(),
                    row.productId(), row.version(), row.occurredAt());
            try {
                sends.put(row.id(), kafka.send(KafkaTopics.PRODUCT_CHANGES, String.valueOf(row.productId()),
                        json.writeValueAsString(event)));
            } catch (RuntimeException exception) {
                error = rootMessage(exception);
                break; // Kafka cannot be reached, so the rest would only time out one by one
            }
        }
        List<Long> confirmed = new ArrayList<>();
        for (Map.Entry<Long, CompletableFuture<?>> send : sends.entrySet()) {
            try {
                send.getValue().join();
                confirmed.add(send.getKey());
            } catch (RuntimeException exception) {
                error = rootMessage(exception);
            }
        }
        if (!confirmed.isEmpty()) {
            jdbc.sql("DELETE FROM outbox_events WHERE id IN (:ids)").param("ids", confirmed).update();
        }
        if (error != null) {
            retryAt = Instant.now().plus(OUTAGE_DELAY);
            log.warn("Kafka unavailable, will retry: unpublished={} retryInSeconds={} error={}",
                    rows.size() - confirmed.size(), OUTAGE_DELAY.toSeconds(), error);
        }
        return confirmed.size();
    }

    public Backlog backlog() {
        return jdbc.sql("""
                SELECT count(*) AS waiting,
                    coalesce(extract(epoch FROM now() - min(occurred_at)), 0)::bigint AS oldest_seconds
                FROM outbox_events
                """).query(Backlog.class).single();
    }

    private static String rootMessage(Throwable exception) {
        Throwable cause = exception;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage();
    }

    public record Backlog(long waiting, long oldestSeconds) {
    }

    private record Row(long id, String type, long productId, long version, Instant occurredAt) {
    }
}
