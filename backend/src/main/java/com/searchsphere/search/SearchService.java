package com.searchsphere.search;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@Service
public class SearchService {

    // The number after ^ is a boost: a match in the name counts five times as much as in the description.
    private static final String SEARCHED_FIELDS = "name^5 brandText^3 categoryText^2 tagsText^2 description";

    private final SolrClient solr;

    public SearchService(SolrClient solr) {
        this.solr = solr;
    }

    public SearchResponse search(SearchQuery query) {
        String words = toWords(query.q());
        if (words.isEmpty()) {
            return new SearchResponse(List.of(), query.page(), query.size(), 0, 0, null);
        }
        SolrClient.SearchResult result = solr.search(toSolrParams(query, words));
        String correction = result.correction();
        // Only correct searches that found nothing, so a valid but unusual word is never replaced.
        if (result.response().numFound() == 0 && correction != null) {
            result = solr.search(toSolrParams(query, toWords(correction)));
        } else {
            correction = null;
        }
        return toResponse(query, result.response(), correction);
    }

    private static SearchResponse toResponse(SearchQuery query, SolrClient.Matches matches, String correction) {
        int totalPages = Math.ceilDiv((int) matches.numFound(), query.size());
        return new SearchResponse(matches.docs().stream().map(ProductDocument::toResponse).toList(),
                query.page(), query.size(), matches.numFound(), totalPages, correction);
    }

    private static MultiValueMap<String, String> toSolrParams(SearchQuery query, String words) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("q", words);
        params.add("defType", "edismax"); // Solr's parser for searching several fields at once
        params.add("qf", SEARCHED_FIELDS);
        params.add("mm", "100%"); // every word must match, though each may match in a different field
        params.add("start", String.valueOf(query.page() * query.size()));
        params.add("rows", String.valueOf(query.size()));
        params.add("sort", sortFor(query.sort()));
        params.add("spellcheck", "true"); // configured in solrconfig.xml
        params.add("json.nl", "map"); // return the correction as a simple JSON object

        // fq narrows the results without changing their scores, and Solr caches each filter.
        // The "term" parser takes the value literally, so user input cannot inject query syntax.
        if (hasText(query.category())) {
            params.add("fq", "{!term f=category}" + query.category());
        }
        if (hasText(query.brand())) {
            params.add("fq", "{!term f=brand}" + query.brand());
        }
        if (query.inStock() != null) {
            params.add("fq", "inStock:" + query.inStock());
        }
        if (query.minPrice() != null || query.maxPrice() != null) {
            params.add("fq", "price:[" + bound(query.minPrice()) + " TO " + bound(query.maxPrice()) + "]");
        }
        return params;
    }

    // Keeps only words and numbers, in lower case. This removes Solr's special characters and its
    // upper-case AND, OR and NOT operators, so any text a visitor types is a valid search.
    static String toWords(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}\\p{M}'’.]+"))
                .filter(word -> word.chars().anyMatch(Character::isLetterOrDigit))
                .collect(Collectors.joining(" "));
    }

    private static String sortFor(String sort) {
        String primary = switch (sort) {
            case "relevance" -> "score desc";
            case "newest" -> "createdAt desc";
            case "price_asc" -> "price asc";
            case "price_desc" -> "price desc";
            case "rating" -> "rating desc";
            default -> throw new IllegalArgumentException("Unknown sort: " + sort);
        };
        // The id breaks ties, so products do not repeat or go missing between pages.
        return primary + ", id asc";
    }

    private static String bound(BigDecimal price) {
        return price == null ? "*" : price.toPlainString();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
