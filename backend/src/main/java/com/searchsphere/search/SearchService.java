package com.searchsphere.search;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@Service
public class SearchService {

    // The number after ^ is a boost: a match in the name counts five times as much as in the description.
    private static final String SEARCHED_FIELDS = "name^5 brandText^3 categoryText^2 tagsText^2 description";

    // Counts products per value. "excludeTags" ignores the facet's own filter, so after choosing one
    // category the other categories still show how many results they would give.
    private static final String FACETS = """
            {"processEmpty": true,
             "categories": {"type": "terms", "field": "category", "limit": 100, "sort": "index",
                            "domain": {"excludeTags": "category"}},
             "brands": {"type": "terms", "field": "brand", "limit": 100, "sort": "index",
                        "domain": {"excludeTags": "brand"}}}""";

    private static final String EVERY_WORD = "100%";
    private static final String ANY_WORD = "1";

    private static final int MAX_SUGGESTIONS = 8;

    private final SolrClient solr;

    public SearchService(SolrClient solr) {
        this.solr = solr;
    }

    public SearchResponse search(SearchQuery query) {
        String words = toWords(query.q());
        if (words.isEmpty()) {
            return new SearchResponse(List.of(), query.page(), query.size(), 0, 0, null, false,
                    new SearchResponse.Facets(List.of(), List.of()), Map.of());
        }
        SolrClient.SearchResult result = solr.search(toSolrParams(query, words, EVERY_WORD));
        String correction = result.correction();
        // Only change searches that found nothing, so a valid but unusual word is never replaced.
        if (result.response().numFound() > 0) {
            return toResponse(query, result, null, false);
        }
        if (correction != null) {
            result = solr.search(toSolrParams(query, toWords(correction), EVERY_WORD));
            return toResponse(query, result, correction, false);
        }
        if (words.contains(" ")) {
            result = solr.search(toSolrParams(query, words, ANY_WORD));
        }
        return toResponse(query, result, null, result.response().numFound() > 0);
    }

    private static SearchResponse toResponse(SearchQuery query, SolrClient.SearchResult result, String correction,
            boolean partialMatch) {
        SolrClient.Matches matches = result.response();
        int totalPages = Math.ceilDiv((int) matches.numFound(), query.size());
        return new SearchResponse(matches.docs().stream().map(ProductDocument::toResponse).toList(),
                query.page(), query.size(), matches.numFound(), totalPages, correction, partialMatch,
                new SearchResponse.Facets(toCounts(result.facets().categories()), toCounts(result.facets().brands())),
                toHighlights(result.highlighting()));
    }

    private static List<SearchResponse.FacetCount> toCounts(SolrClient.Facet facet) {
        return facet == null ? List.of() : facet.buckets().stream()
                .map(bucket -> new SearchResponse.FacetCount(bucket.val(), bucket.count())).toList();
    }

    private static Map<String, SearchResponse.Highlight> toHighlights(
            Map<String, Map<String, List<String>>> highlighting) {
        return highlighting.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                entry -> new SearchResponse.Highlight(
                        toParts(entry.getValue().get("name")), toParts(entry.getValue().get("description")))));
    }

    private static List<SearchResponse.TextPart> toParts(List<String> snippets) {
        return snippets == null || snippets.isEmpty()
                ? List.of() : SearchResponse.TextPart.parse(snippets.getFirst());
    }

    public List<String> suggest(String text) {
        String words = toWords(text);
        if (words.isEmpty()) {
            return List.of();
        }
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("q", words);
        params.add("defType", "edismax");
        params.add("qf", "nameSuggest"); // holds the beginnings of each word in the name
        params.add("mm", EVERY_WORD);
        params.add("rows", String.valueOf(MAX_SUGGESTIONS));
        params.add("sort", "score desc, id asc");
        return solr.search(params).response().docs().stream().map(ProductDocument::name).distinct().toList();
    }

    private static MultiValueMap<String, String> toSolrParams(SearchQuery query, String words, String minimumMatch) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("q", words);
        params.add("defType", "edismax"); // Solr's parser for searching several fields at once
        params.add("qf", SEARCHED_FIELDS);
        params.add("pf", "name^10"); // prefer names that contain the words next to each other, in order
        params.add("mm", minimumMatch); // each word may match in a different field
        params.add("start", String.valueOf(query.page() * query.size()));
        params.add("rows", String.valueOf(query.size()));
        params.add("sort", sortFor(query.sort()));
        params.add("spellcheck", "true"); // configured in solrconfig.xml
        params.add("json.facet", FACETS);
        params.add("hl", "true"); // highlighting: marks the matching words
        params.add("hl.method", "unified");
        // Without this, a field is only marked if it contains every word of the search by itself.
        params.add("hl.weightMatches", "false");
        params.add("hl.fl", "name,description");
        params.add("f.name.hl.bs.type", "WHOLE"); // the full name, but only the best sentence of a description
        params.add("hl.snippets", "1");
        params.add("hl.tag.pre", String.valueOf(SearchResponse.TextPart.START));
        params.add("hl.tag.post", String.valueOf(SearchResponse.TextPart.END));
        params.add("json.nl", "map"); // return the correction as a simple JSON object

        // fq narrows the results without changing their scores, and Solr caches each filter.
        // The "term" parser takes the value literally, so user input cannot inject query syntax.
        if (hasText(query.category())) {
            params.add("fq", "{!term f=category tag=category}" + query.category());
        }
        if (hasText(query.brand())) {
            params.add("fq", "{!term f=brand tag=brand}" + query.brand());
        }
        if (query.inStock() != null) {
            params.add("fq", "inStock:" + query.inStock());
        }
        if (query.minRating() != null) {
            params.add("fq", "rating:[" + query.minRating() + " TO *]");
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
