package com.searchsphere.indexing;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.searchsphere.product.Product;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.search.DocumentRejectedException;
import com.searchsphere.search.ProductDocument;
import com.searchsphere.search.SearchUnavailableException;
import com.searchsphere.search.SolrClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class IndexingService {

    private static final Logger log = LoggerFactory.getLogger(IndexingService.class);
    private static final int BATCH_SIZE = 500;
    private static final Duration OUTAGE_DELAY = Duration.ofSeconds(5);

    private final ProductRepository repository;
    private final SolrClient solr;
    private final IndexQueue queue;

    public IndexingService(ProductRepository repository, SolrClient solr, IndexQueue queue) {
        this.repository = repository;
        this.solr = solr;
        this.queue = queue;
    }

    // Incremental indexing: sends one batch of waiting changes. Returns how many tasks it handled.
    // Safe to run twice or on two servers at once, because Solr ignores versions it already has.
    public int processDue() {
        List<IndexQueue.Task> tasks = queue.due(BATCH_SIZE);
        if (!tasks.isEmpty()) {
            process(tasks);
        }
        return tasks.size();
    }

    private void process(List<IndexQueue.Task> tasks) {
        // Loads the current data, so a waiting task always sends the newest version.
        Map<Long, Product> products = repository
                .findAllById(tasks.stream().map(IndexQueue.Task::productId).toList()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        List<Long> deleted = tasks.stream().map(IndexQueue.Task::productId)
                .filter(id -> !products.containsKey(id)).toList();
        try {
            if (!products.isEmpty()) {
                solr.addIfNewer(products.values().stream().map(ProductDocument::from).toList());
            }
            if (!deleted.isEmpty()) {
                solr.delete(deleted);
            }
            queue.complete(tasks);
        } catch (DocumentRejectedException exception) {
            if (tasks.size() > 1) {
                // One bad product must not block the rest, so find it by sending them one at a time.
                tasks.forEach(task -> process(List.of(task)));
            } else {
                IndexQueue.Task task = tasks.getFirst();
                log.error("Solr rejected product: productId={} version={} attempt={} error={}",
                        task.productId(), task.version(), task.attempts() + 1, describe(exception));
                queue.reject(task, describe(exception));
            }
        } catch (SearchUnavailableException exception) {
            log.warn("Solr unavailable, will retry: tasks={} retryInSeconds={} error={}",
                    tasks.size(), OUTAGE_DELAY.toSeconds(), describe(exception));
            queue.postpone(tasks, describe(exception), OUTAGE_DELAY);
        }
    }

    // Full rebuild. Overwrites every document, even with an equal version, so schema changes take effect.
    public ReindexResult reindexAll() {
        long start = System.nanoTime();
        int indexed = 0;
        long lastId = 0;
        // Works through the table in id order, so only one batch is held in memory at a time.
        List<Product> batch = repository.findFirst500ByIdGreaterThanOrderById(lastId);
        while (!batch.isEmpty()) {
            indexed += overwrite(batch);
            lastId = batch.getLast().getId();
            batch = repository.findFirst500ByIdGreaterThanOrderById(lastId);
        }
        // Catches products changed or removed while the rebuild was running, and any that were rejected.
        ReconcileResult check = reconcile();
        queue.retryFailed();
        long tookMs = (System.nanoTime() - start) / 1_000_000;
        log.info("Full reindex finished: indexed={} queued={} tookMs={}",
                indexed, check.missing() + check.outdated(), tookMs);
        return new ReindexResult(indexed, tookMs);
    }

    private int overwrite(List<Product> products) {
        try {
            solr.overwrite(products.stream().map(ProductDocument::from).toList());
            return products.size();
        } catch (DocumentRejectedException exception) {
            if (products.size() > 1) {
                return products.stream().mapToInt(product -> overwrite(List.of(product))).sum();
            }
            log.error("Solr rejected product: productId={} error={}",
                    products.getFirst().getId(), describe(exception));
            return 0;
        }
    }

    // Compares the versions on both sides and repairs any difference, whatever caused it.
    public ReconcileResult reconcile() {
        solr.commit();
        // Solr is read first. A product changed in between then looks outdated, which is harmless;
        // the other way round, a brand new product could look like a leftover and be removed.
        Map<Long, Long> inSolr = solr.versions();
        Map<Long, Long> inDatabase = repository.findVersions().stream()
                .collect(Collectors.toMap(ProductRepository.IdAndVersion::id, ProductRepository.IdAndVersion::version));

        Map<Long, Long> toIndex = new HashMap<>();
        List<Long> toRemove = new ArrayList<>(inSolr.keySet().stream()
                .filter(id -> !inDatabase.containsKey(id)).toList());
        int leftovers = toRemove.size();
        int missing = 0;
        for (Map.Entry<Long, Long> product : inDatabase.entrySet()) {
            Long indexedVersion = inSolr.get(product.getKey());
            if (product.getValue().equals(indexedVersion)) {
                continue;
            }
            toIndex.put(product.getKey(), product.getValue());
            if (indexedVersion == null) {
                missing++;
            } else if (indexedVersion > product.getValue()) {
                // Only possible if the database was reset. Solr would ignore the lower version.
                toRemove.add(product.getKey());
            }
        }
        queue.addMissing(toIndex);
        if (!toRemove.isEmpty()) {
            solr.delete(toRemove);
            solr.commit();
        }
        ReconcileResult result = new ReconcileResult(missing, toIndex.size() - missing, leftovers);
        log.info("Index check finished: missing={} outdated={} removed={}",
                result.missing(), result.outdated(), result.removed());
        return result;
    }

    private static String describe(SearchUnavailableException exception) {
        String message = String.valueOf(exception.getCause().getMessage());
        return message.length() <= 500 ? message : message.substring(0, 500);
    }

    public record ReindexResult(int indexed, long tookMs) {
    }

    public record ReconcileResult(int missing, int outdated, int removed) {
    }
}
