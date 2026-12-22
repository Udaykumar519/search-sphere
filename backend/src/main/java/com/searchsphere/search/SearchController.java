package com.searchsphere.search;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SearchController {

    private final SearchService service;

    public SearchController(SearchService service) {
        this.service = service;
    }

    @GetMapping("/api/search")
    public SearchResponse search(@Valid @ModelAttribute SearchQuery query) {
        return service.search(query);
    }

    // Product names that complete what the visitor has typed so far.
    @GetMapping("/api/search/suggestions")
    public SuggestionsResponse suggest(@RequestParam(defaultValue = "") @Size(max = 200) String q) {
        return new SuggestionsResponse(service.suggest(q));
    }

    public record SuggestionsResponse(List<String> suggestions) {
    }
}
