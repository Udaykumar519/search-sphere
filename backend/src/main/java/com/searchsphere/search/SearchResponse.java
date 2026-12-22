package com.searchsphere.search;

import java.util.List;

import com.searchsphere.product.ProductResponse;

// correctedQuery is set only when the original text found nothing and a corrected spelling was used.
public record SearchResponse(List<ProductResponse> items, int page, int size, long totalItems, int totalPages,
        String correctedQuery) {
}
