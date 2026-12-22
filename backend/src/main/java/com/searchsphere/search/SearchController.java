package com.searchsphere.search;

import com.searchsphere.product.ProductPageResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SearchController {

    private final SearchService service;

    public SearchController(SearchService service) {
        this.service = service;
    }

    @GetMapping("/api/search")
    public ProductPageResponse search(@Valid @ModelAttribute SearchQuery query) {
        return service.search(query);
    }
}
