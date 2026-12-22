package com.searchsphere;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

// Throwaway PostgreSQL, Kafka and Solr for tests. Image versions match compose.yaml.
@TestConfiguration(proxyBeanMethods = false)
public class TestContainersConfiguration {

    // @ServiceConnection points the datasource at this container.
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }

    @Bean
    @ServiceConnection
    KafkaContainer kafka() {
        return new KafkaContainer("apache/kafka:4.4.0");
    }

    // Uses the real schema, so tests fail if the code and the schema disagree.
    @Bean
    GenericContainer<?> solr() {
        return new GenericContainer<>("solr:10.1.0-slim")
                .withExposedPorts(8983)
                .withEnv("SOLR_HEAP", "256m")
                .withCopyFileToContainer(MountableFile.forHostPath("../infrastructure/solr/products"),
                        "/config/products")
                .withCommand("bash", "-c",
                        "precreate-core products /config/products && exec solr-fg --user-managed")
                .waitingFor(Wait.forHttp("/solr/products/select").forPort(8983));
    }

    @Bean
    DynamicPropertyRegistrar solrProperties(GenericContainer<?> solr) {
        return registry -> registry.add("solr.url",
                () -> "http://" + solr.getHost() + ":" + solr.getMappedPort(8983) + "/solr/products");
    }
}
