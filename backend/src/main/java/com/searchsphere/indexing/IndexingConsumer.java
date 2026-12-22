package com.searchsphere.indexing;

import com.searchsphere.events.KafkaTopics;
import com.searchsphere.events.ProductEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

// Reads product events and updates Solr. Kafka remembers how far each group has read, so after a
// restart it continues from there, possibly repeating the last few messages.
@Component
public class IndexingConsumer {

    static final String GROUP = "search-indexer";

    private final IndexingService service;
    private final DeadLetters deadLetters;
    private final JsonMapper json;
    private volatile String lastError;

    public IndexingConsumer(IndexingService service, DeadLetters deadLetters, JsonMapper json) {
        this.service = service;
        this.deadLetters = deadLetters;
        this.json = json;
    }

    // Failures are handled in KafkaErrorHandling.
    @KafkaListener(id = GROUP, topics = KafkaTopics.PRODUCT_CHANGES, concurrency = "3")
    void onProductEvent(ConsumerRecord<String, String> message) {
        ProductEvent event = json.readValue(message.value(), ProductEvent.class);
        service.indexProduct(event.productId());
        lastError = null;
    }

    @KafkaListener(id = "dead-letter-recorder", topics = KafkaTopics.DEAD_LETTERS)
    void onDeadLetter(ConsumerRecord<String, String> message) {
        deadLetters.record(message);
    }

    void failed(String error) {
        lastError = error;
    }

    // Why the consumer is currently stuck, or null if its last message succeeded.
    String lastError() {
        return lastError;
    }
}
