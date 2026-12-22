package com.searchsphere.indexing;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

import com.searchsphere.TestContainersConfiguration;
import com.searchsphere.product.Product;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.product.ProductRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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
