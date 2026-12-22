package com.searchsphere.indexing;

import java.util.List;

import com.searchsphere.common.ApiExceptionHandler;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.search.SearchController;
import com.searchsphere.search.SearchService;
import com.searchsphere.search.SolrClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SolrUnavailableTest {

    @Test
    void returns503WhenSolrCannotBeReached() throws Exception {
        ProductRepository repository = mock(ProductRepository.class);
        when(repository.findFirst500ByIdGreaterThanOrderById(anyLong())).thenReturn(List.of());
        // Nothing listens on port 1, so the connection is refused.
        SolrClient solr = new SolrClient("http://localhost:1/solr/products");
        IndexQueue queue = mock(IndexQueue.class);
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new IndexingController(new IndexingService(repository, solr, queue), queue),
                        new SearchController(new SearchService(solr)))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        mockMvc.perform(post("/api/admin/reindex"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(get("/api/search?q=shoes")).andExpect(status().isServiceUnavailable());
    }
}
