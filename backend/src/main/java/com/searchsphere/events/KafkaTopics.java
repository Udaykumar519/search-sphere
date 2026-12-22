package com.searchsphere.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopics {

    public static final String PRODUCT_CHANGES = "product-changes";
    public static final String DEAD_LETTERS = "product-changes.dead-letters";

    // Kafka keeps order only within a partition. Messages use the product id as their key, so all
    // changes to one product share a partition, while three partitions allow three parallel readers.
    @Bean
    NewTopic productChangesTopic() {
        return TopicBuilder.name(PRODUCT_CHANGES).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic deadLettersTopic() {
        return TopicBuilder.name(DEAD_LETTERS).partitions(1).replicas(1).build();
    }
}
