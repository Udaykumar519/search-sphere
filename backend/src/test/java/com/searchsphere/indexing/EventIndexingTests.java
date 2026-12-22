package com.searchsphere.indexing;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import com.searchsphere.TestContainersConfiguration;
import com.searchsphere.events.KafkaTopics;
import com.searchsphere.events.Outbox;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.product.ProductRequest;
import com.searchsphere.product.ProductService;
import com.searchsphere.search.SolrClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The whole route: product change, outbox, Kafka, consumer, Solr.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestContainersConfiguration.class)
class EventIndexingTests {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductService products;
    @Autowired
    private ProductRepository repository;
    @Autowired
    private Outbox outbox;
    @Autowired
    private IndexingConsumer consumer;
    @Value("${solr.url}")
    private String solrUrl;
    @Autowired
    private DeadLetters deadLetters;
    @Autowired
    private ConsumerLag lag;
    @Autowired
    private IndexingService service;
    @Autowired
    private SolrClient solr;
    @Autowired
    private KafkaTemplate<String, String> kafka;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private TransactionTemplate transaction;
    private static KafkaListenerEndpointRegistry consumers;

    @BeforeEach
    void setUp(@Autowired KafkaListenerEndpointRegistry registry) {
        consumers = registry;
        startConsumers();
        jdbc.sql("DELETE FROM outbox_events").update();
        awaitConsumed();
        jdbc.sql("DELETE FROM dead_letters").update();
        repository.deleteAllInBatch();
        service.reconcile(); // empties Solr, because the database is empty
    }

    // Other test classes share this application and expect the consumers to be off.
    @AfterAll
    static void stopConsumers() {
        consumers.getListenerContainers().forEach(MessageListenerContainer::stop);
    }

    @Test
    void createUpdateAndDeleteReachSolr() {
        long id = products.create(request("First")).id();
        publishAndAwait();
        assertThat(solr.versions()).containsOnlyKeys(id);

        products.update(id, request("Second"));
        products.update(id, request("Third"));
        publishAndAwait();
        assertThat(solr.versions()).containsEntry(id, repository.findById(id).orElseThrow().getVersion());

        products.delete(id);
        publishAndAwait();
        assertThat(solr.versions()).isEmpty();
    }

    @Test
    void aRolledBackChangeLeavesNoEvent() {
        transaction.executeWithoutResult(status -> {
            products.create(request("Never saved"));
            status.setRollbackOnly();
        });
        assertThat(outbox.backlog().waiting()).isZero();
    }

    @Test
    void repeatedAndLateEventsDoNoHarm() {
        long kept = products.create(request("Kept")).id();
        long removed = products.create(request("Removed")).id();
        products.delete(removed);
        publishAndAwait();

        for (int i = 0; i < 2; i++) {
            outbox.add("ProductCreated", kept, 0);
            outbox.add("ProductUpdated", removed, 0); // arrives after the deletion
        }
        publishAndAwait();

        assertThat(solr.versions()).containsOnlyKeys(kept);
    }

    @Test
    void messagesSentWhileTheConsumerIsStoppedAreNotLost() {
        consumers.getListenerContainers().forEach(MessageListenerContainer::stop);
        long id = products.create(request("Patient")).id();
        outbox.publishPending();
        assertThat(lag.messages()).isEqualTo(1);

        startConsumers();
        awaitConsumed();
        solr.commit();

        assertThat(solr.versions()).containsOnlyKeys(id);
    }

    @Test
    void duringASolrOutageTheConsumerWaitsInsteadOfGivingUp() {
        String cores = solrUrl.replace("/products", "/admin/cores");
        long id;
        RestClient.create(cores).get().uri("?action=UNLOAD&core=products").retrieve().toBodilessEntity();
        try {
            id = products.create(request("Waiting")).id();
            outbox.publishPending();
            await().until(() -> consumer.lastError() != null);
            assertThat(lag.messages()).isEqualTo(1);
        } finally {
            RestClient.create(cores).get().uri("?action=CREATE&name=products&instanceDir=products")
                    .retrieve().toBodilessEntity();
        }
        awaitConsumed();
        solr.commit();

        assertThat(solr.versions()).containsOnlyKeys(id);
        assertThat(deadLetters.count()).isZero();
        assertThat(consumer.lastError()).isNull();
    }

    @Test
    void aProductSolrRejectsBecomesADeadLetterAndCanBeRetried() throws Exception {
        long bad = products.create(request("Troublesome")).id();
        // Solr refuses single values over 32 KB. The API would not accept this tag, so set it directly.
        jdbc.sql("UPDATE products SET tags = ARRAY[repeat('x', 40000)] WHERE id = :id").param("id", bad).update();
        long good = products.create(request("Fine")).id();
        publishAndAwait();
        await().until(() -> deadLetters.count() == 1);

        assertThat(solr.versions()).containsOnlyKeys(good);
        mockMvc.perform(get("/api/admin/indexing"))
                .andExpect(jsonPath("$.unpublished").value(0))
                .andExpect(jsonPath("$.consumerLag").value(0))
                .andExpect(jsonPath("$.deadLetterCount").value(1))
                .andExpect(jsonPath("$.deadLetters[0].productId").value(bad))
                .andExpect(jsonPath("$.deadLetters[0].error").isNotEmpty());

        jdbc.sql("UPDATE products SET tags = '{}' WHERE id = :id").param("id", bad).update();
        mockMvc.perform(post("/api/admin/dead-letters/retry")).andExpect(jsonPath("$.retried").value(1));
        publishAndAwait();
        assertThat(solr.versions()).containsOnlyKeys(good, bad);
        assertThat(deadLetters.count()).isZero();
    }

    @Test
    void anUnreadableMessageIsSetAsideAndCanBeDiscarded() throws Exception {
        kafka.send(KafkaTopics.PRODUCT_CHANGES, "not-a-number", "not json").join();
        awaitConsumed();
        await().until(() -> deadLetters.count() == 1);
        DeadLetters.DeadLetter letter = deadLetters.latest(1).getFirst();
        assertThat(letter.payload()).isEqualTo("not json");

        mockMvc.perform(post("/api/admin/dead-letters/retry")).andExpect(jsonPath("$.retried").value(0));
        mockMvc.perform(delete("/api/admin/dead-letters/{id}", letter.id())).andExpect(status().isNoContent());
        assertThat(deadLetters.count()).isZero();
    }

    private static void startConsumers() {
        consumers.getListenerContainers().forEach(MessageListenerContainer::start);
    }

    private void publishAndAwait() {
        while (outbox.publishPending() > 0) {
            // keep going until the outbox is empty
        }
        awaitConsumed();
        solr.commit();
    }

    private void awaitConsumed() {
        await().atMost(Duration.ofSeconds(30)).until(() -> Long.valueOf(0).equals(lag.messages()));
    }

    private static ProductRequest request(String name) {
        return new ProductRequest(name, "Description", "Northpeak", "Outdoors",
                new BigDecimal("89.99"), 4.5, true, List.of("outdoor"));
    }
}
