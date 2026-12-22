package com.searchsphere.indexing;

import java.nio.charset.StandardCharsets;

import com.searchsphere.events.KafkaTopics;
import com.searchsphere.search.DocumentRejectedException;
import com.searchsphere.search.SearchUnavailableException;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.transaction.TransactionException;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaErrorHandling {

    private static final Logger log = LoggerFactory.getLogger(KafkaErrorHandling.class);

    // An outage affects every message, so the consumer waits at the current one for as long as it takes.
    static final BackOff OUTAGE = new FixedBackOff(5_000, FixedBackOff.UNLIMITED_ATTEMPTS);
    // A bad message would block all later ones, so after two more tries it goes to the dead letters.
    static final BackOff BAD_MESSAGE = new FixedBackOff(1_000, 2);

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka,
            ObjectProvider<IndexingConsumer> consumer) {
        // Partition -1 lets Kafka choose.
        DeadLetterPublishingRecoverer toDeadLetters = new DeadLetterPublishingRecoverer(kafka,
                (message, exception) -> new TopicPartition(KafkaTopics.DEAD_LETTERS, -1));
        toDeadLetters.setHeadersFunction((message, exception) -> new RecordHeaders().add(
                DeadLetters.ERROR_HEADER, rootMessage(exception).getBytes(StandardCharsets.UTF_8)));
        DefaultErrorHandler handler = new DefaultErrorHandler(toDeadLetters, BAD_MESSAGE);
        handler.setBackOffFunction((message, exception) -> backOffFor(exception));
        handler.setLogLevel(KafkaException.Level.DEBUG); // the line below replaces a long stack trace
        handler.setRetryListeners((message, exception, attempt) -> {
            String error = rootMessage(exception);
            log.warn("Indexing failed: productId={} partition={} offset={} attempt={} error={}",
                    message.key(), message.partition(), message.offset(), attempt, error);
            consumer.getObject().failed(error);
        });
        return handler;
    }

    static BackOff backOffFor(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof DocumentRejectedException) {
                return BAD_MESSAGE;
            }
            if (cause instanceof SearchUnavailableException || cause instanceof DataAccessException
                    || cause instanceof TransactionException) {
                return OUTAGE;
            }
        }
        return BAD_MESSAGE;
    }

    static String rootMessage(Throwable exception) {
        Throwable cause = exception;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }
}
