package com.searchsphere.indexing;

import java.math.BigDecimal;
import java.util.List;

import com.searchsphere.product.Product;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.product.ProductRequest;
import com.searchsphere.search.DocumentRejectedException;
import com.searchsphere.search.SearchUnavailableException;
import com.searchsphere.search.SolrClient;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IndexingServiceTest {

    @Test
    void oneRejectedProductDoesNotStopARebuild() {
        ProductRepository repository = mock(ProductRepository.class);
        SolrClient solr = mock(SolrClient.class);
        when(repository.findFirst500ByIdGreaterThanOrderById(0)).thenReturn(List.of(product(1), product(2), product(3)));
        doThrow(new DocumentRejectedException(new RuntimeException("bad field"))).when(solr)
                .overwrite(argThat(documents -> documents != null
                        && documents.stream().anyMatch(document -> document.id().equals("2"))));

        assertThat(new IndexingService(repository, solr).reindexAll().indexed()).isEqualTo(2);
    }

    @Test
    void outagesAreRetriedForeverButBadMessagesAreNot() {
        RuntimeException cause = new RuntimeException("cause");
        assertThat(KafkaErrorHandling.backOffFor(new RuntimeException(new SearchUnavailableException(cause))))
                .isSameAs(KafkaErrorHandling.OUTAGE);
        assertThat(KafkaErrorHandling.backOffFor(new RuntimeException(new DataAccessResourceFailureException("db"))))
                .isSameAs(KafkaErrorHandling.OUTAGE);
        assertThat(KafkaErrorHandling.backOffFor(new RuntimeException(new DocumentRejectedException(cause))))
                .isSameAs(KafkaErrorHandling.BAD_MESSAGE);
        assertThat(KafkaErrorHandling.backOffFor(new RuntimeException(cause)))
                .isSameAs(KafkaErrorHandling.BAD_MESSAGE);
    }

    private static Product product(long id) {
        Product product = new Product(new ProductRequest("Name", "Description", "Brand", "Category",
                BigDecimal.TEN, 4.0, true, List.of()));
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }
}
