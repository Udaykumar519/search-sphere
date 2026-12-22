package com.searchsphere.indexing;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.searchsphere.events.KafkaTopics;
import jakarta.annotation.PreDestroy;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.ListOffsetsResult.ListOffsetsResultInfo;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

// How many published messages the indexing consumer has not finished yet.
@Component
public class ConsumerLag {

    private static final Logger log = LoggerFactory.getLogger(ConsumerLag.class);
    private static final long TIMEOUT_SECONDS = 2;

    private final KafkaAdmin kafkaAdmin;
    private Admin admin;

    public ConsumerLag(KafkaAdmin kafkaAdmin) {
        this.kafkaAdmin = kafkaAdmin;
    }

    // Returns null when Kafka cannot be reached.
    public synchronized Long messages() {
        try {
            if (admin == null) {
                admin = Admin.create(kafkaAdmin.getConfigurationProperties());
            }
            int partitionCount = admin.describeTopics(List.of(KafkaTopics.PRODUCT_CHANGES))
                    .allTopicNames().get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .get(KafkaTopics.PRODUCT_CHANGES).partitions().size();
            Map<TopicPartition, OffsetSpec> partitions = IntStream.range(0, partitionCount)
                    .mapToObj(number -> new TopicPartition(KafkaTopics.PRODUCT_CHANGES, number))
                    .collect(Collectors.toMap(partition -> partition, partition -> OffsetSpec.latest()));
            Map<TopicPartition, ListOffsetsResultInfo> ends = admin.listOffsets(partitions).all()
                    .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            Map<TopicPartition, OffsetAndMetadata> done = admin.listConsumerGroupOffsets(IndexingConsumer.GROUP)
                    .partitionsToOffsetAndMetadata().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return ends.entrySet().stream().mapToLong(end -> {
                OffsetAndMetadata position = done.get(end.getKey());
                return end.getValue().offset() - (position == null ? 0 : position.offset());
            }).sum();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception exception) {
            log.debug("Could not read the consumer lag", exception);
            return null;
        }
    }

    @PreDestroy
    synchronized void close() {
        if (admin != null) {
            admin.close(Duration.ofSeconds(1));
        }
    }
}
