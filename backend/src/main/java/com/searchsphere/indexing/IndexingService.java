package com.searchsphere.indexing;

import java.util.List;

import com.searchsphere.product.Product;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.search.ProductDocument;
import com.searchsphere.search.SolrClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class IndexingService {

    private static final Logger log = LoggerFactory.getLogger(IndexingService.class);

    private final ProductRepository repository;
    private final SolrClient solr;

    public IndexingService(ProductRepository repository, SolrClient solr) {
        this.repository = repository;
        this.solr = solr;
    }

    // Safe to repeat: Solr replaces documents that have the same id.
    public ReindexResult reindexAll() {
        long start = System.nanoTime();
        int indexed = 0;
        long lastId = 0;
        // Works through the table in id order, so only one batch is held in memory at a time.
        List<Product> batch = repository.findFirst500ByIdGreaterThanOrderById(lastId);
        while (!batch.isEmpty()) {
            solr.add(batch.stream().map(ProductDocument::from).toList());
            indexed += batch.size();
            lastId = batch.getLast().getId();
            batch = repository.findFirst500ByIdGreaterThanOrderById(lastId);
        }
        solr.commit();
        long tookMs = (System.nanoTime() - start) / 1_000_000;
        log.info("Indexed {} products in {} ms", indexed, tookMs);
        return new ReindexResult(indexed, tookMs);
    }

    public record ReindexResult(int indexed, long tookMs) {
    }
}
