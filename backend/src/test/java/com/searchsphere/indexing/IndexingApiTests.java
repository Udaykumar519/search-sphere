package com.searchsphere.indexing;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.searchsphere.TestContainersConfiguration;
import com.searchsphere.product.Product;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.product.ProductRequest;
import com.searchsphere.product.ProductService;
import com.searchsphere.search.ProductDocument;
import com.searchsphere.search.SolrClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestContainersConfiguration.class)
class IndexingApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository repository;

    @Autowired
    private IndexingService service;

    @Autowired
    private SolrClient solr;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private ProductService products;

    @Value("${solr.url}")
    private String solrUrl;

    @BeforeEach
    void setUp() {
        repository.deleteAllInBatch();
        RestClient.create(solrUrl).post().uri("/update?commit=true").contentType(MediaType.APPLICATION_JSON)
                .body("{\"delete\": {\"query\": \"*:*\"}}").retrieve().toBodilessEntity();
    }

    @Test
    void indexesProductsSoWordsMatchInAnyOrderAndForm() throws Exception {
        repository.save(new Product(request("Trail Running Shoes")));
        repository.save(new Product(request("Desk Lamp")));

        reindex(2);

        assertThat(count("name:(shoe AND trail)")).isEqualTo(1);
        assertThat(count("brandText:northpeak")).isEqualTo(2);
        assertThat(count("brand:Northpeak AND price:89.99 AND inStock:true AND tags:outdoor")).isEqualTo(2);
    }

    @Test
    void reindexingReplacesDocumentsInsteadOfDuplicatingThem() throws Exception {
        Product product = repository.save(new Product(request("Old Name")));
        reindex(1);

        product.apply(request("New Name"));
        repository.save(product);
        reindex(1);

        assertThat(count("*:*")).isEqualTo(1);
        assertThat(count("name:new")).isEqualTo(1);
        assertThat(count("name:old")).isZero();
    }

    @Test
    void indexesMoreThanOneBatch() throws Exception {
        repository.saveAll(IntStream.range(0, 501).mapToObj(i -> new Product(request("Item " + i))).toList());

        reindex(501);

        assertThat(count("*:*")).isEqualTo(501);
    }

    @Test
    void oldAndRepeatedUpdatesAreIgnored() {
        long id = products.create(request("Old Name")).id();
        ProductDocument old = ProductDocument.from(repository.findById(id).orElseThrow());
        products.update(id, request("New Name"));
        service.reindexAll();

        solr.addIfNewer(List.of(old));
        solr.addIfNewer(List.of(ProductDocument.from(repository.findById(id).orElseThrow())));
        solr.commit();

        assertThat(count("name:new")).isEqualTo(1);
        assertThat(count("*:*")).isEqualTo(1);
    }

    @Test
    void checkRepairsMissingOutdatedAndLeftoverDocuments() throws Exception {
        long missing = products.create(request("Missing")).id();
        long outdated = products.create(request("Outdated")).id();
        long leftover = products.create(request("Leftover")).id();
        service.reindexAll();
        solr.delete(List.of(missing));
        products.update(outdated, request("Fresh"));
        jdbc.sql("DELETE FROM products WHERE id = :id").param("id", leftover).update();

        mockMvc.perform(post("/api/admin/reconcile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.missing").value(1))
                .andExpect(jsonPath("$.outdated").value(1))
                .andExpect(jsonPath("$.removed").value(1));

        assertThat(solr.versions()).isEqualTo(databaseVersions());
        assertThat(count("name:fresh")).isEqualTo(1);
    }

    @Test
    void checkRecoversWhenTheIndexIsAheadOfAResetDatabase() {
        long id = products.create(request("First")).id();
        products.update(id, request("Second"));
        service.reindexAll();
        jdbc.sql("UPDATE products SET version = 0, name = 'Restored' WHERE id = :id").param("id", id).update();

        service.reconcile();

        assertThat(count("name:restored")).isEqualTo(1);
    }

    private Map<Long, Long> databaseVersions() {
        return repository.findAll().stream().collect(Collectors.toMap(Product::getId, Product::getVersion));
    }

    private void reindex(int expected) throws Exception {
        mockMvc.perform(post("/api/admin/reindex"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indexed").value(expected));
    }

    private long count(String query) {
        return RestClient.create(solrUrl).get().uri("/select?rows=0&q={query}", query)
                .retrieve().body(SolrResult.class).response().numFound();
    }

    private static ProductRequest request(String name) {
        return new ProductRequest(name, "Description", "Northpeak", "Outdoors",
                new BigDecimal("89.99"), 4.5, true, List.of("outdoor"));
    }

    record SolrResult(Response response) {
        record Response(long numFound) {
        }
    }
}
