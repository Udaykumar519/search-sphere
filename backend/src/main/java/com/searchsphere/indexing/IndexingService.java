package com.searchsphere.indexing;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import com.searchsphere.product.Product;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.search.DocumentRejectedException;
import com.searchsphere.search.ProductDocument;
import com.searchsphere.search.SolrClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class IndexingService {

    private static final Logger log = LoggerFactory.getLogger(IndexingService.class);
    private static final int BATCH_SIZE = 500;

    private final ProductRepository repository;
    private final SolrClient solr;

    public IndexingService(ProductRepository repository, SolrClient solr) {
        this.repository = repository;
        this.solr = solr;
    }

    // Copies the current state of one product, so repeated or late events cannot bring back old data
    // or a deleted product.
    public void indexProduct(long id) {
        repository.findById(id).ifPresentOrElse(
                product -> solr.addIfNewer(List.of(ProductDocument.from(product))),
                () -> solr.delete(List.of(id)));
    }

    // Full rebuild. Overwrites every document, even with an equal version, so schema changes take effect.
    public ReindexResult reindexAll() {
        long start = System.nanoTime();
        int indexed = 0;
        long lastId = 0;
        // Works through the table in id order, so only one batch is held in memory at a time.
        List<Product> batch = repository.findFirst500ByIdGreaterThanOrderById(lastId);
        while (!batch.isEmpty()) {
            indexed += send(batch, solr::overwrite);
            lastId = batch.getLast().getId();
            batch = repository.findFirst500ByIdGreaterThanOrderById(lastId);
        }
        // Catches products changed or removed while the rebuild was running.
        reconcile();
        long tookMs = (System.nanoTime() - start) / 1_000_000;
        log.info("Full reindex finished: indexed={} tookMs={}", indexed, tookMs);
        return new ReindexResult(indexed, tookMs);
    }

    // Compares the versions on both sides and repairs any difference, whatever caused it.
    public ReconcileResult reconcile() {
        solr.commit();
        // Solr is read first. A product changed in between then looks outdated, which is harmless;
        // the other way round, a brand new product could look like a leftover and be removed.
        Map<Long, Long> inSolr = solr.versions();
        Map<Long, Long> inDatabase = repository.findVersions().stream()
                .collect(Collectors.toMap(ProductRepository.IdAndVersion::id, ProductRepository.IdAndVersion::version));

        List<Long> toRemove = new ArrayList<>(inSolr.keySet().stream()
                .filter(id -> !inDatabase.containsKey(id)).toList());
        int leftovers = toRemove.size();
        List<Long> toIndex = new ArrayList<>();
        int missing = 0;
        for (Map.Entry<Long, Long> product : inDatabase.entrySet()) {
            Long indexedVersion = inSolr.get(product.getKey());
            if (product.getValue().equals(indexedVersion)) {
                continue;
            }
            toIndex.add(product.getKey());
            if (indexedVersion == null) {
                missing++;
            } else if (indexedVersion > product.getValue()) {
                // Only possible if the database was reset. Solr would ignore the lower version.
                toRemove.add(product.getKey());
            }
        }
        if (!toRemove.isEmpty()) {
            solr.delete(toRemove);
        }
        for (int from = 0; from < toIndex.size(); from += BATCH_SIZE) {
            List<Long> ids = toIndex.subList(from, Math.min(from + BATCH_SIZE, toIndex.size()));
            send(repository.findAllById(ids), solr::addIfNewer);
        }
        solr.commit();
        ReconcileResult result = new ReconcileResult(missing, toIndex.size() - missing, leftovers);
        log.info("Index check finished: missing={} outdated={} removed={}",
                result.missing(), result.outdated(), result.removed());
        return result;
    }

    // Returns how many products Solr accepted.
    private int send(List<Product> products, Consumer<List<ProductDocument>> sender) {
        if (products.isEmpty()) {
            return 0;
        }
        try {
            sender.accept(products.stream().map(ProductDocument::from).toList());
            return products.size();
        } catch (DocumentRejectedException exception) {
            if (products.size() > 1) {
                // One bad product must not block the rest, so find it by sending them one at a time.
                return products.stream().mapToInt(product -> send(List.of(product), sender)).sum();
            }
            log.error("Solr rejected product: productId={} error={}",
                    products.getFirst().getId(), KafkaErrorHandling.rootMessage(exception));
            return 0;
        }
    }

    public record ReindexResult(int indexed, long tookMs) {
    }

    public record ReconcileResult(int missing, int outdated, int removed) {
    }
}
