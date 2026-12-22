package com.searchsphere.indexing;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import com.searchsphere.events.Outbox;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Messages the consumer gave up on, kept in PostgreSQL for inspection.
@Component
public class DeadLetters {

    static final String ERROR_HEADER = "indexing-error";
    private static final int MAX_LENGTH = 500;

    private final JdbcClient jdbc;
    private final Outbox outbox;

    public DeadLetters(JdbcClient jdbc, Outbox outbox) {
        this.jdbc = jdbc;
        this.outbox = outbox;
    }

    void record(ConsumerRecord<String, String> message) {
        Header error = message.headers().lastHeader(ERROR_HEADER);
        jdbc.sql("""
                INSERT INTO dead_letters (topic_partition, topic_offset, failed_at, product_id, payload, error)
                VALUES (:partition, :offset, :failedAt, :productId, :payload, :error) ON CONFLICT DO NOTHING
                """)
                .param("partition", message.partition()).param("offset", message.offset())
                .param("failedAt", Timestamp.from(Instant.ofEpochMilli(message.timestamp())))
                .param("productId", productId(message.key()))
                .param("payload", clean(message.value()))
                .param("error", error == null ? null : clean(new String(error.value(), StandardCharsets.UTF_8)))
                .update();
    }

    // Sends the products through the normal route again, as new events. Messages without a usable
    // product id cannot be retried and stay in the list until they are discarded.
    @Transactional
    public int retryAll() {
        List<Long> productIds = jdbc.sql(
                "DELETE FROM dead_letters WHERE product_id IS NOT NULL RETURNING product_id")
                .query(Long.class).list().stream().distinct().toList();
        productIds.forEach(id -> outbox.add("ProductUpdated", id, 0));
        return productIds.size();
    }

    public void discard(long id) {
        jdbc.sql("DELETE FROM dead_letters WHERE id = :id").param("id", id).update();
    }

    public long count() {
        return jdbc.sql("SELECT count(*) FROM dead_letters").query(Long.class).single();
    }

    public List<DeadLetter> latest(int limit) {
        return jdbc.sql("""
                SELECT id, product_id, payload, error, failed_at FROM dead_letters ORDER BY id DESC LIMIT :limit
                """).param("limit", limit).query((row, number) -> new DeadLetter(row.getLong("id"),
                        row.getObject("product_id", Long.class), row.getString("payload"), row.getString("error"),
                        row.getTimestamp("failed_at").toInstant())).list();
    }

    private static Long productId(String key) {
        try {
            return Long.valueOf(key);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    // PostgreSQL text cannot hold the zero character, and very long texts are not useful here.
    private static String clean(String text) {
        if (text == null) {
            return null;
        }
        String cleaned = text.replace("\0", "");
        return cleaned.length() <= MAX_LENGTH ? cleaned : cleaned.substring(0, MAX_LENGTH);
    }

    public record DeadLetter(long id, Long productId, String payload, String error, Instant failedAt) {
    }
}
