package com.searchsphere.common;

import com.searchsphere.product.ProductController;
import com.searchsphere.product.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ConcurrentEditTest {

    @Test
    void returns409WhenTwoEditsCollide() throws Exception {
        ProductService service = mock(ProductService.class);
        when(service.update(eq(1L), any())).thenThrow(new ObjectOptimisticLockingFailureException("Product", 1L));

        MockMvcBuilders.standaloneSetup(new ProductController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build()
                .perform(put("/api/products/1").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name": "a", "description": "b", "brand": "c", "category": "d",
                         "price": 1, "rating": 1, "inStock": true, "tags": []}
                        """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
