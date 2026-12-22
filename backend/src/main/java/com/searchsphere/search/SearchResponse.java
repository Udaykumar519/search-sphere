package com.searchsphere.search;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.searchsphere.product.ProductResponse;

// correctedQuery is set only when the original text found nothing and a corrected spelling was used.
// partialMatch means no product had every word, so the items match only some of them.
// highlights is keyed by product id.
public record SearchResponse(List<ProductResponse> items, int page, int size, long totalItems, int totalPages,
        String correctedQuery, boolean partialMatch, Facets facets, Map<String, Highlight> highlights) {

    public record Facets(List<FacetCount> categories, List<FacetCount> brands) {
    }

    public record FacetCount(String value, long count) {
    }

    // A list is empty when nothing matched in that field.
    public record Highlight(List<TextPart> name, List<TextPart> description) {
    }

    // Plain text pieces instead of HTML, so clients never have to trust markup built from product data.
    public record TextPart(String text, boolean match) {

        static final char START = '\uE000';
        static final char END = '\uE001';

        // Splits text in which Solr has put START and END around each match.
        static List<TextPart> parse(String marked) {
            List<TextPart> parts = new ArrayList<>();
            boolean match = false;
            int from = 0;
            for (int i = 0; i <= marked.length(); i++) {
                if (i == marked.length() || marked.charAt(i) == START || marked.charAt(i) == END) {
                    if (i > from) {
                        parts.add(new TextPart(marked.substring(from, i), match));
                    }
                    match = i < marked.length() && marked.charAt(i) == START;
                    from = i + 1;
                }
            }
            return parts;
        }
    }
}
