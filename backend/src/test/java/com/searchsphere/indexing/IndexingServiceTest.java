package com.searchsphere.indexing;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import com.searchsphere.product.Product;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.product.ProductRequest;
import com.searchsphere.search.DocumentRejectedException;
import com.searchsphere.search.SearchUnavailableException;
import com.searchsphere.search.SolrClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IndexingServiceTest {

    private static final IndexQueue.Task GOOD = new IndexQueue.Task(1, 3, 0);
    private static final IndexQueue.Task BAD = new IndexQueue.Task(2, 5, 0);

    private final ProductRepository repository = mock(ProductRepository.class);
    private final SolrClient solr = mock(SolrClient.class);
    private final IndexQueue queue = mock(IndexQueue.class);
    private final IndexingService service = new IndexingService(repository, solr, queue);

    @BeforeEach
    void setUp() {
        when(queue.due(anyInt())).thenReturn(List.of(GOOD, BAD));
        when(repository.findAllById(any())).thenAnswer(call -> {
            List<Long> ids = call.getArgument(0);
            return ids.stream().map(IndexingServiceTest::product).toList();
        });
    }

    @Test
    void anOutageKeepsEveryTaskForLater() {
        doThrow(new SearchUnavailableException(new RuntimeException("refused"))).when(solr).addIfNewer(anyList());

        service.processDue();

        verify(queue).postpone(eq(List.of(GOOD, BAD)), eq("refused"), any(Duration.class));
        verify(queue, never()).complete(anyList());
        verify(queue, never()).reject(any(), any());
    }

    @Test
    void oneRejectedProductDoesNotBlockTheOthers() {
        doThrow(new DocumentRejectedException(new RuntimeException("bad field"))).when(solr)
                .addIfNewer(argThat(documents -> documents != null
                        && documents.stream().anyMatch(document -> document.id().equals("2"))));

        service.processDue();

        verify(queue).complete(List.of(GOOD));
        verify(queue).reject(BAD, "bad field");
        verify(queue, never()).complete(List.of(BAD));
    }

    private static Product product(long id) {
        Product product = new Product(new ProductRequest("Name", "Description", "Brand", "Category",
                BigDecimal.TEN, 4.0, true, List.of()));
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }
}
